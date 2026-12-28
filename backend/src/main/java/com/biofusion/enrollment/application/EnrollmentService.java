package com.biofusion.enrollment.application;

import com.biofusion.audit.AuditRecorder;
import com.biofusion.matching.domain.BiometricMatcher;
import com.biofusion.matching.domain.BiometricMatcher.CaptureDetails;
import com.biofusion.matching.domain.BiometricMatcher.Modality;
import com.biofusion.person.application.PersonService;
import com.biofusion.person.domain.PersonStatus;
import com.biofusion.shared.ApiException;
import com.biofusion.storage.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class EnrollmentService {
    public record View(UUID id, UUID personId, String status, int version, List<String> modalities) {}
    public record SampleResult(String modality, boolean simulated) {}

    private final JdbcClient db;
    private final TransactionTemplate tx;
    private final PersonService persons;
    private final AuditRecorder audit;
    private final Encryption encryption;
    private final SampleStore store;
    private final List<BiometricMatcher> matchers;

    public EnrollmentService(JdbcClient db, TransactionTemplate tx, PersonService persons,
            AuditRecorder audit, Encryption encryption, SampleStore store, List<BiometricMatcher> matchers) {
        this.db = db;
        this.tx = tx;
        this.persons = persons;
        this.audit = audit;
        this.encryption = encryption;
        this.store = store;
        this.matchers = matchers;
    }

    public UUID recordBasis(UUID personId, String type, String evidence, String username) {
        requireActivePerson(personId);
        var id = UUID.randomUUID();
        tx.executeWithoutResult(s -> {
            db.sql("""
                    INSERT INTO app.legal_basis (id, person_id, basis_type, evidence_ref, recorded_by)
                    SELECT ?, ?, ?, ?, id FROM app.app_user WHERE lower(username) = lower(?)""")
                .params(id, personId, type, evidence, username).update();
            audit.record("LEGAL_BASIS_RECORDED", id, null);
        });
        return id;
    }

    public void withdrawBasis(UUID id) {
        tx.executeWithoutResult(s -> {
            int changed = db.sql("UPDATE app.legal_basis SET withdrawn_at = now() WHERE id = ? AND withdrawn_at IS NULL")
                    .param(id).update();
            if (changed == 0) throw conflict("NOT_WITHDRAWABLE", "Unknown or already withdrawn");
            audit.record("LEGAL_BASIS_WITHDRAWN", id, null);
        });
    }

    public View create(UUID personId, UUID basisId) {
        requireActivePerson(personId);
        var id = UUID.randomUUID();
        tx.executeWithoutResult(s -> {
            int added = db.sql("""
                    INSERT INTO app.enrollment (id, person_id, legal_basis_id, status)
                    SELECT ?, person_id, id, 'DRAFT' FROM app.legal_basis
                    WHERE id = ? AND person_id = ? AND withdrawn_at IS NULL""")
                .params(id, basisId, personId).update();
            if (added == 0) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NO_LEGAL_BASIS", "No current legal basis");
            }
            audit.record("ENROLLMENT_CREATED", id, null);
        });
        return get(id);
    }

    public View get(UUID id) {
        var modalities = db.sql("SELECT DISTINCT modality FROM bio.biometric_template WHERE enrollment_id = ?")
                .param(id).query(String.class).list();
        return db.sql("SELECT * FROM app.enrollment WHERE id = ?").param(id)
                .query((rs, n) -> new View(id, rs.getObject("person_id", UUID.class),
                        rs.getString("status"), rs.getInt("version"), modalities))
                .optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Enrollment not found"));
    }

    public SampleResult addSample(UUID enrollmentId, Modality modality, byte[] image,
                                  Integer finger, Integer dpi) {
        boolean isFinger = modality == Modality.FINGERPRINT;
        if (isFinger && (finger == null || finger < 1 || finger > 10 || dpi == null || dpi <= 0)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_CAPTURE_DETAILS",
                    "Fingerprint needs fingerPosition (1-10) and dpi");
        }
        checkOpen(enrollmentId);
        var type = ImageCheck.check(image, isFinger ? Set.of("png", "bmp", "tif") : Set.of("png", "jpeg"));
        var matcher = matchers.stream().filter(m -> m.modality() == modality).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "UNAVAILABLE", "No matcher available"));

        var counter = isFinger ? "rejected_finger" : "rejected_face";
        int rejected = db.sql("SELECT " + counter + " FROM app.enrollment WHERE id = ?")
                .param(enrollmentId).query(Integer.class).single();
        if (rejected >= 5) throw conflict("ATTEMPT_LIMIT", "Use the fallback procedure");

        byte[] template;
        try {
            template = matcher.extract(image, new CaptureDetails(finger, dpi));   // outside any database transaction
        } catch (ApiException e) {
            db.sql("UPDATE app.enrollment SET %1$s = least(%1$s + 1, 5) WHERE id = ?".formatted(counter))
                .param(enrollmentId).update();
            throw e;
        }

        var templateId = UUID.randomUUID();
        var sampleId = UUID.randomUUID();
        var context = enrollmentId + "|" + modality;
        try {
            tx.executeWithoutResult(s -> {
                db.sql("SELECT id FROM app.enrollment WHERE id = ? FOR UPDATE")
                    .param(enrollmentId).query(UUID.class).single();
                checkOpen(enrollmentId);
                var sealed = encryption.encrypt(template, templateId + "|" + context);
                db.sql("""
                        INSERT INTO bio.biometric_template
                          (id, enrollment_id, modality, finger_position, matcher_id, ciphertext, nonce, key_id)
                        VALUES (?, ?, ?, ?, ?, ?, ?, 'k1')""")
                    .params(templateId, enrollmentId, modality.name(), isFinger ? finger : null,
                            matcherId(matcher), sealed.ciphertext(), sealed.nonce()).update();
                db.sql("""
                        INSERT INTO bio.biometric_sample
                          (id, template_id, storage_key, key_id, content_type, size_bytes, dpi)
                        VALUES (?, ?, ?, 'k1', ?, ?, ?)""")
                    .params(sampleId, templateId, sampleId.toString(), type, image.length,
                            isFinger ? dpi : null).update();
                db.sql("UPDATE app.enrollment SET " + counter + " = 0 WHERE id = ?")
                    .param(enrollmentId).update();
                store.save(sampleId.toString(), image, sampleId + "|" + context);
                audit.record("SAMPLE_ADDED", enrollmentId, null);
            });
        } catch (DuplicateKeyException e) {
            throw conflict("ALREADY_ENROLLED", "A template already exists");
        } catch (RuntimeException e) {
            store.delete(sampleId.toString());   // no orphan files
            throw e;
        }
        return new SampleResult(modality.name(), matcher.info().simulated());
    }

    public View activate(UUID id, int version) {
        var current = get(id);
        try {
            tx.executeWithoutResult(s -> {
                checkOpen(id);
                if (current.modalities().isEmpty()) {
                    throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NO_TEMPLATE", "Add a sample first");
                }
                db.sql("""
                        UPDATE app.enrollment SET status = 'REVOKED', revoked_at = now(),
                          revoke_reason = 'Replaced', version = version + 1
                        WHERE person_id = ? AND status = 'ACTIVE' AND id <> ?""")
                    .params(current.personId(), id).update();
                int changed = db.sql("""
                        UPDATE app.enrollment SET status = 'ACTIVE', activated_at = now(), version = version + 1
                        WHERE id = ? AND status = 'DRAFT' AND version = ?""")
                    .params(id, version).update();
                if (changed == 0) throw conflict("STALE_VERSION", "Reload the enrollment");
                audit.record("ENROLLMENT_ACTIVATED", id, null);
            });
        } catch (DuplicateKeyException e) {
            throw conflict("ALREADY_ACTIVE", "Another enrollment was activated");
        }
        return get(id);
    }

    public View revoke(UUID id, String reason, int version) {
        tx.executeWithoutResult(s -> {
            int changed = db.sql("""
                    UPDATE app.enrollment
                    SET status = 'REVOKED', revoked_at = now(), revoke_reason = ?,
                        version = version + 1
                    WHERE id = ? AND status <> 'REVOKED' AND version = ?""")
                    .params(reason, id, version).update();
            if (changed == 0) throw conflict("STALE_VERSION", "Enrollment is closed or stale");
            audit.record("ENROLLMENT_REVOKED", id, reason);
        });
        return get(id);
    }

    public void requestDeletion(UUID id) {
        tx.executeWithoutResult(s -> {
            int changed = db.sql("""
                    UPDATE app.enrollment SET deletion_requested_at = now()
                    WHERE id = ? AND status = 'REVOKED' AND deleted_at IS NULL
                      AND deletion_requested_at IS NULL""")
                    .param(id).update();
            if (changed == 0) throw conflict("NOT_REVOKED", "Enrollment is not revoked or deletion already requested");
            audit.record("DELETION_REQUESTED", id, null);
        });
    }

    private void checkOpen(UUID id) {
        var view = get(id);
        requireActivePerson(view.personId());
        boolean withdrawn = db.sql("""
                SELECT l.withdrawn_at IS NOT NULL FROM app.enrollment e
                JOIN app.legal_basis l ON l.id = e.legal_basis_id WHERE e.id = ?""")
            .param(id).query(Boolean.class).single();
        if (view.status().equals("REVOKED") || withdrawn) {
            throw conflict("ENROLLMENT_CLOSED", "Revoked or basis withdrawn");
        }
    }

    private void requireActivePerson(UUID id) {
        if (persons.get(id).getStatus() != PersonStatus.ACTIVE) {
            throw conflict("PERSON_INACTIVE", "Person is inactive");
        }
    }

    private UUID matcherId(BiometricMatcher m) {
        var i = m.info();
        db.sql("""
                INSERT INTO app.matcher_registration
                  (id, modality, engine, model_version, template_format, simulated)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING""")
            .params(m.modality().name(), i.engine(), i.modelVersion(), i.templateFormat(), i.simulated()).update();
        return db.sql("""
                SELECT id FROM app.matcher_registration
                WHERE engine = ? AND model_version = ? AND template_format = ?""")
            .params(i.engine(), i.modelVersion(), i.templateFormat()).query(UUID.class).single();
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
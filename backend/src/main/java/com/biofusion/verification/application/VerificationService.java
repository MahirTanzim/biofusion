package com.biofusion.verification.application;

import com.biofusion.audit.AuditRecorder;
import com.biofusion.matching.domain.BiometricMatcher;
import com.biofusion.matching.domain.BiometricMatcher.CaptureDetails;
import com.biofusion.policy.application.PolicyService;
import com.biofusion.policy.domain.DecisionPolicy;
import com.biofusion.shared.ApiException;
import com.biofusion.storage.Encryption;
import java.nio.ByteBuffer;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class VerificationService {
    public enum Mode { FACE, FINGERPRINT, MULTIMODAL }

    public record View(UUID attemptId, String outcome, List<String> reasonCodes,
                       boolean retryable, boolean simulated, boolean calibrated,
                       int policyVersion, Instant completedAt) {}
    public record PageView(List<View> items, int page, int size, long total) {}

    private record TemplateData(UUID id, byte[] ciphertext, byte[] nonce, UUID matcherId,
                                String engine, String modelVersion, String templateFormat) {}
    private record ModalityOutcome(DecisionPolicy.Decision decision, String reasonCode,
                                   Double score, UUID matcherId, int durationMs,
                                   boolean simulated, boolean retryable, byte[] digest) {}

    private final JdbcClient db;
    private final TransactionTemplate tx;
    private final Encryption encryption;
    private final PolicyService policies;
    private final AuditRecorder audit;
    private final List<BiometricMatcher> matchers;

    public VerificationService(JdbcClient db, TransactionTemplate tx, Encryption encryption,
                               PolicyService policies, AuditRecorder audit,
                               List<BiometricMatcher> matchers) {
        this.db = db;
        this.tx = tx;
        this.encryption = encryption;
        this.policies = policies;
        this.audit = audit;
        this.matchers = matchers;
    }

    public View verify(UUID personId, Mode mode, byte[] faceImage, byte[] fingerImage,
                       Integer fingerPosition, Integer dpi, UUID idemKey, String username) {
        byte[] hash = requestHash(personId, mode, faceImage, fingerImage, fingerPosition, dpi);
        UUID userId = db.sql("SELECT id FROM app.app_user WHERE lower(username) = lower(?)")
                .param(username).query(UUID.class).single();
        UUID existing = beginIdempotency(userId, idemKey, hash);
        if (existing != null) return get(existing);
        try {
            checkRateLimit(personId, userId, idemKey);

            var policy = policies.active();
            UUID enrollmentId = db.sql("""
                    SELECT e.id FROM app.enrollment e
                    JOIN app.person p ON p.id = e.person_id
                    WHERE e.person_id = ? AND e.status = 'ACTIVE' AND p.status = 'ACTIVE'""")
                    .param(personId).query(UUID.class).optional()
                    .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                            "NO_ACTIVE_ENROLLMENT", "Person has no active enrollment"));
            UUID attemptId = createAttempt(personId, enrollmentId, userId, policy.id(), mode);

            ModalityOutcome face = null;
            ModalityOutcome finger = null;
            if (mode == Mode.FACE || mode == Mode.MULTIMODAL) {
                face = performModality(attemptId, enrollmentId, BiometricMatcher.Modality.FACE,
                        faceImage, null, null, policy);
            }
            if (mode == Mode.FINGERPRINT || mode == Mode.MULTIMODAL) {
                finger = performModality(attemptId, enrollmentId, BiometricMatcher.Modality.FINGERPRINT,
                        fingerImage, fingerPosition, dpi, policy);
            }

            DecisionPolicy.Decision outcome = mode == Mode.MULTIMODAL
                    ? DecisionPolicy.fuse(face.decision(), finger.decision())
                    : (mode == Mode.FACE ? face.decision() : finger.decision());
            boolean simulated = (face != null && face.simulated())
                    || (finger != null && finger.simulated());
            boolean retryable = (face != null && face.retryable())
                    || (finger != null && finger.retryable());

            completeAttempt(attemptId, userId, idemKey, outcome, simulated, retryable,
                    face, finger, policy);
            return get(attemptId);
        } catch (RuntimeException e) {
            db.sql("DELETE FROM app.idempotency_record WHERE user_id = ? AND idem_key = ?")
                    .params(userId, idemKey).update();
            throw e;
        }
    }

    public View get(UUID attemptId) {
        var attempt = db.sql("""
                SELECT va.id, va.outcome, va.simulated, va.completed_at, va.operator_id,
                       fp.version AS policy_version, fp.calibrated
                FROM app.verification_attempt va
                JOIN app.fusion_policy fp ON fp.id = va.policy_id
                WHERE va.id = ?""")
                .param(attemptId).query((rs, n) -> new Attempt(
                        rs.getObject("id", UUID.class), rs.getString("outcome"),
                        rs.getBoolean("simulated"), rs.getBoolean("calibrated"),
                        rs.getInt("policy_version"),
                        rs.getObject("completed_at", java.sql.Timestamp.class).toInstant(),
                        rs.getObject("operator_id", UUID.class)))
                .optional().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "NOT_FOUND", "Verification attempt not found"));
        var reasons = db.sql("""
                SELECT reason_code FROM app.modality_result
                WHERE attempt_id = ? AND reason_code IS NOT NULL""")
                .param(attemptId).query(String.class).list();
        boolean retryable = attempt.outcome().equals("ERROR")
                && reasons.stream().noneMatch("INCOMPATIBLE_TEMPLATE"::equals);
        return new View(attempt.id(), attempt.outcome(), reasons, retryable,
                attempt.simulated(), attempt.calibrated(), attempt.policyVersion(),
                attempt.completedAt());
    }

    private record Attempt(UUID id, String outcome, boolean simulated, boolean calibrated,
                           int policyVersion, Instant completedAt, UUID operatorId) {}

    public View getFor(UUID attemptId, String username, boolean readAll) {
        UUID userId = db.sql("SELECT id FROM app.app_user WHERE lower(username) = lower(?)")
                .param(username).query(UUID.class).single();
        UUID operatorId = db.sql("SELECT operator_id FROM app.verification_attempt WHERE id = ?")
                .param(attemptId).query(UUID.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "NOT_FOUND", "Verification attempt not found"));
        if (!readAll && !operatorId.equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                    "Verification attempt not found");
        }
        audit.record("VERIFICATION_VIEWED", attemptId, null);
        return get(attemptId);
    }

    public PageView history(UUID personId, Instant from, Instant to, String outcome,
                            String mode, int page, int size, String username, boolean readAll) {
        int limit = Math.clamp(size, 1, 100);
        int offset = Math.max(page, 0) * limit;
        var filters = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (personId != null) {
            filters.append(" AND va.person_id = ?");
            params.add(personId);
        }
        if (from != null) {
            filters.append(" AND va.created_at >= ?");
            params.add(from);
        }
        if (to != null) {
            filters.append(" AND va.created_at <= ?");
            params.add(to);
        }
        if (outcome != null) {
            filters.append(" AND va.outcome = ?");
            params.add(outcome);
        }
        if (mode != null) {
            filters.append(" AND va.mode = ?");
            params.add(mode);
        }
        if (!readAll) {
            filters.append(" AND va.operator_id = (SELECT id FROM app.app_user WHERE lower(username) = lower(?))");
            params.add(username);
        }
        long total = db.sql("SELECT count(*) FROM app.verification_attempt va" + filters)
                .params(params.toArray()).query(Long.class).single();
        var sql = new StringBuilder("""
                SELECT va.id FROM app.verification_attempt va""")
                .append(filters)
                .append(" ORDER BY va.created_at DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);
        var ids = db.sql(sql.toString()).params(params.toArray()).query(UUID.class).list();
        var items = ids.stream().map(this::get).toList();
        audit.record("VERIFICATION_HISTORY_VIEWED", null, null);
        return new PageView(items, Math.max(page, 0), limit, total);
    }

    private UUID beginIdempotency(UUID userId, UUID key, byte[] hash) {
        try {
            tx.executeWithoutResult(s -> db.sql("""
                    INSERT INTO app.idempotency_record (user_id, idem_key, request_hash)
                    VALUES (?, ?, ?)""").params(userId, key, hash).update());
            return null;
        } catch (DuplicateKeyException e) {
            var row = db.sql("""
                    SELECT request_hash, resource_id FROM app.idempotency_record
                    WHERE user_id = ? AND idem_key = ?""")
                    .params(userId, key).query((rs, n) -> new Idempotency(
                            rs.getBytes("request_hash"), rs.getObject("resource_id", UUID.class)))
                    .single();
            if (!Arrays.equals(row.hash(), hash)) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "IDEMPOTENCY_MISMATCH",
                        "Idempotency key was used for different content");
            }
            if (row.resourceId() == null) {
                throw new ApiException(HttpStatus.CONFLICT, "REQUEST_IN_PROGRESS",
                        "A request with this key is still running");
            }
            return row.resourceId();
        }
    }

    private void checkRateLimit(UUID personId, UUID userId, UUID idemKey) {
        int attempts = db.sql("""
                SELECT count(*) FROM app.verification_attempt
                WHERE person_id = ? AND created_at > now() - interval '10 minutes'""")
                .param(personId).query(Integer.class).single();
        if (attempts >= 5) {
            db.sql("DELETE FROM app.idempotency_record WHERE user_id = ? AND idem_key = ?")
                    .params(userId, idemKey).update();
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many verification attempts for this person");
        }
    }

    private record Idempotency(byte[] hash, UUID resourceId) {}

    private UUID createAttempt(UUID personId, UUID enrollmentId, UUID userId,
                               UUID policyId, Mode mode) {
        var id = UUID.randomUUID();
        tx.executeWithoutResult(s -> db.sql("""
                INSERT INTO app.verification_attempt
                  (id, person_id, enrollment_id, operator_id, policy_id, mode, outcome)
                VALUES (?, ?, ?, ?, ?, ?, 'PENDING')""")
                .params(id, personId, enrollmentId, userId, policyId, mode.name()).update());
        return id;
    }

    private ModalityOutcome performModality(UUID attemptId, UUID enrollmentId,
            BiometricMatcher.Modality modality, byte[] image, Integer finger, Integer dpi,
            PolicyService.Policy policy) {
        var template = loadTemplate(enrollmentId, modality, finger);
        if (template == null) {
            return new ModalityOutcome(DecisionPolicy.Decision.INCONCLUSIVE,
                    "MODALITY_NOT_ENROLLED", null, null, 0, false, false, null);
        }
        BiometricMatcher matcher;
        try {
            matcher = matchers.stream().filter(m -> m.modality() == modality)
                    .filter(m -> compatible(m.info(), template))
                    .findFirst().orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_CONTENT,
                            "INCOMPATIBLE_TEMPLATE", "No compatible matcher"));
        } catch (RuntimeException e) {
            return errorOutcome("INCOMPATIBLE_TEMPLATE", false);
        }

        byte[] digest = digest(image);
        if (wasReused(digest)) {
            return new ModalityOutcome(DecisionPolicy.Decision.INCONCLUSIVE,
                    "REUSED_SAMPLE", null, template.matcherId(), 0,
                    matcher.info().simulated(), false, digest);
        }
        if (!matcher.available()) return errorOutcome("UNAVAILABLE", true);

        long start = System.nanoTime();
        try {
            byte[] probe = matcher.extract(image, new CaptureDetails(finger, dpi));
            byte[] reference = encryption.decrypt(template.ciphertext(), template.nonce(),
                    template.id() + "|" + enrollmentId + "|" + modality);
            double score = matcher.compare(probe, reference);
            int duration = (int) ((System.nanoTime() - start) / 1_000_000);
            double reject = modality == BiometricMatcher.Modality.FACE
                    ? policy.faceReject() : policy.fingerprintReject();
            double accept = modality == BiometricMatcher.Modality.FACE
                    ? policy.faceAccept() : policy.fingerprintAccept();
            return new ModalityOutcome(DecisionPolicy.classify(score, reject, accept),
                    null, score, template.matcherId(), duration, matcher.info().simulated(), false,
                    digest);
        } catch (ApiException e) {
            if (Set.of("NO_SUBJECT", "MULTIPLE_SUBJECTS", "LOW_QUALITY", "UNSUPPORTED_INPUT")
                    .contains(e.code())) {
                return new ModalityOutcome(DecisionPolicy.Decision.INCONCLUSIVE,
                        e.code(), null, template.matcherId(), 0,
                        matcher.info().simulated(), true, digest);
            }
            return errorOutcome(e.code(), !"INCOMPATIBLE_TEMPLATE".equals(e.code()));
        } catch (RuntimeException e) {
            return errorOutcome("INTERNAL", true);
        }
    }

    private ModalityOutcome errorOutcome(String code, boolean retryable) {
        return new ModalityOutcome(DecisionPolicy.Decision.ERROR, code,
                null, null, 0, false, retryable, null);
    }

    private TemplateData loadTemplate(UUID enrollmentId, BiometricMatcher.Modality modality,
                                      Integer finger) {
        return db.sql("""
                SELECT bt.id, bt.ciphertext, bt.nonce, bt.matcher_id,
                       mr.engine, mr.model_version, mr.template_format
                FROM bio.biometric_template bt
                JOIN app.matcher_registration mr ON mr.id = bt.matcher_id
                WHERE bt.enrollment_id = ? AND bt.modality = ?
                  AND bt.finger_position IS NOT DISTINCT FROM ?""")
                .params(enrollmentId, modality.name(), finger)
                .query((rs, n) -> new TemplateData(rs.getObject("id", UUID.class),
                        rs.getBytes("ciphertext"), rs.getBytes("nonce"),
                        rs.getObject("matcher_id", UUID.class), rs.getString("engine"),
                        rs.getString("model_version"), rs.getString("template_format")))
                .optional().orElse(null);
    }

    private boolean compatible(BiometricMatcher.Info info, TemplateData template) {
        return info.engine().equals(template.engine())
                && info.modelVersion().equals(template.modelVersion())
                && info.templateFormat().equals(template.templateFormat());
    }

    private boolean wasReused(byte[] digest) {
        return db.sql("""
                SELECT EXISTS (
                  SELECT 1 FROM app.modality_result mr
                  JOIN app.verification_attempt va ON va.id = mr.attempt_id
                  WHERE mr.sample_digest = ? AND va.outcome <> 'ERROR')""")
                .param(digest).query(Boolean.class).single();
    }

    private void completeAttempt(UUID attemptId, UUID userId, UUID idemKey,
                                 DecisionPolicy.Decision outcome, boolean simulated,
                                 boolean retryable, ModalityOutcome face,
                                 ModalityOutcome finger, PolicyService.Policy policy) {
        tx.executeWithoutResult(s -> {
            db.sql("""
                    UPDATE app.verification_attempt
                    SET outcome = ?, simulated = ?, completed_at = now()
                    WHERE id = ? AND outcome = 'PENDING'""")
                    .params(outcome.name(), simulated, attemptId).update();
            if (face != null) insertResult(attemptId, BiometricMatcher.Modality.FACE, face);
            if (finger != null) insertResult(attemptId, BiometricMatcher.Modality.FINGERPRINT, finger);
            db.sql("""
                    UPDATE app.idempotency_record SET resource_id = ?
                    WHERE user_id = ? AND idem_key = ?""")
                    .params(attemptId, userId, idemKey).update();
            audit.record("VERIFICATION_COMPLETED", attemptId, null);
        });
    }

    private void insertResult(UUID attemptId, BiometricMatcher.Modality modality,
                              ModalityOutcome result) {
        db.sql("""
                INSERT INTO app.modality_result
                  (attempt_id, modality, matcher_id, score, decision, reason_code,
                   sample_digest, duration_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(attemptId, modality.name(), result.matcherId(), result.score(),
                        result.decision().name(), result.reasonCode(), result.digest(),
                        result.durationMs()).update();
    }

    private static byte[] digest(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] requestHash(UUID personId, Mode mode, byte[] face, byte[] finger,
                                      Integer position, Integer dpi) {
        try {
            var md = MessageDigest.getInstance("SHA-256");
            md.update(personId.toString().getBytes());
            md.update(mode.name().getBytes());
            if (face != null) md.update(face);
            if (finger != null) md.update(finger);
            if (position != null) md.update(ByteBuffer.allocate(4).putInt(position).array());
            if (dpi != null) md.update(ByteBuffer.allocate(4).putInt(dpi).array());
            return md.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

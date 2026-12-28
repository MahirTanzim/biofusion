package com.biofusion.policy.application;

import com.biofusion.audit.AuditRecorder;
import com.biofusion.shared.ApiException;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PolicyService {
    public record Policy(UUID id, int version, boolean calibrated, double faceReject,
                         double faceAccept, double fingerprintReject, double fingerprintAccept) {}
    public record View(UUID id, int version, String status, boolean calibrated) {}

    private final JdbcClient db;
    private final TransactionTemplate tx;
    private final AuditRecorder audit;

    public PolicyService(JdbcClient db, TransactionTemplate tx, AuditRecorder audit) {
        this.db = db;
        this.tx = tx;
        this.audit = audit;
    }

    public Policy active() {
        return db.sql("""
                SELECT id, version, calibrated,
                       (rules->'face'->>'reject')::double precision AS face_reject,
                       (rules->'face'->>'accept')::double precision AS face_accept,
                       (rules->'fingerprint'->>'reject')::double precision AS fingerprint_reject,
                       (rules->'fingerprint'->>'accept')::double precision AS fingerprint_accept
                FROM app.fusion_policy WHERE status = 'ACTIVE'""")
                .query((rs, n) -> new Policy(rs.getObject("id", UUID.class),
                        rs.getInt("version"), rs.getBoolean("calibrated"),
                        rs.getDouble("face_reject"), rs.getDouble("face_accept"),
                        rs.getDouble("fingerprint_reject"), rs.getDouble("fingerprint_accept")))
                .optional().orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "NO_ACTIVE_POLICY", "No active fusion policy"));
    }

    public List<View> list() {
        return db.sql("SELECT id, version, status, calibrated FROM app.fusion_policy ORDER BY version DESC")
                .query((rs, n) -> new View(rs.getObject("id", UUID.class), rs.getInt("version"),
                        rs.getString("status"), rs.getBoolean("calibrated"))).list();
    }

    public UUID create(double faceReject, double faceAccept, double fingerprintReject,
                       double fingerprintAccept, boolean calibrated) {
        if (faceReject > faceAccept || fingerprintReject > fingerprintAccept) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_THRESHOLDS",
                    "Reject threshold cannot exceed accept threshold");
        }
        var id = UUID.randomUUID();
        var rules = """
                {"face":{"reject":%s,"accept":%s},
                 "fingerprint":{"reject":%s,"accept":%s},
                 "fusion":"STRICT_TWO_MATCH"}""".formatted(
                faceReject, faceAccept, fingerprintReject, fingerprintAccept);
        try {
            tx.executeWithoutResult(s -> {
                db.sql("""
                        INSERT INTO app.fusion_policy
                          (id, version, status, calibrated, rules)
                        SELECT ?, coalesce(max(version), 0) + 1, 'DRAFT', ?, CAST(? AS jsonb)
                        FROM app.fusion_policy""")
                        .params(id, calibrated, rules).update();
                audit.record("POLICY_DRAFTED", id, null);
            });
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "POLICY_CONFLICT", "Policy version conflict");
        }
        return id;
    }

    public void activate(UUID id, String note, String username) {
        tx.executeWithoutResult(s -> {
            int current = db.sql("""
                    UPDATE app.fusion_policy SET status = 'RETIRED'
                    WHERE status = 'ACTIVE'""").update();
            int changed = db.sql("""
                    UPDATE app.fusion_policy
                    SET status = 'ACTIVE', validation_note = ?, activated_by =
                      (SELECT id FROM app.app_user WHERE lower(username) = lower(?)),
                        activated_at = now()
                    WHERE id = ? AND status = 'DRAFT'""")
                    .params(note, username, id).update();
            if (changed == 0) {
                throw new ApiException(HttpStatus.CONFLICT, "POLICY_NOT_DRAFT",
                        "Policy is not a draft");
            }
            audit.record("POLICY_ACTIVATED", id, null);
        });
    }
}

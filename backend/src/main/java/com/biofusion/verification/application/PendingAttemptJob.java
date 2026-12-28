package com.biofusion.verification.application;

import com.biofusion.audit.AuditRecorder;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class PendingAttemptJob {
    private final JdbcClient db;
    private final TransactionTemplate tx;
    private final AuditRecorder audit;

    public PendingAttemptJob(JdbcClient db, TransactionTemplate tx, AuditRecorder audit) {
        this.db = db;
        this.tx = tx;
        this.audit = audit;
    }

    @Scheduled(fixedDelayString = "${biofusion.pending-attempt-delay-ms:60000}")
    public void expirePending() {
        var attempts = db.sql("""
                SELECT id, mode FROM app.verification_attempt
                WHERE outcome = 'PENDING'
                  AND created_at < now() - interval '5 minutes'""")
                .query((rs, n) -> new Attempt(rs.getObject("id", UUID.class),
                        rs.getString("mode"))).list();
        attempts.forEach(this::expire);
    }

    private void expire(Attempt attempt) {
        tx.executeWithoutResult(s -> {
            int changed = db.sql("""
                    UPDATE app.verification_attempt
                    SET outcome = 'ERROR', completed_at = now()
                    WHERE id = ? AND outcome = 'PENDING'""")
                    .param(attempt.id()).update();
            if (changed == 0) return;
            if ("MULTIMODAL".equals(attempt.mode())) {
                db.sql("""
                        INSERT INTO app.modality_result
                          (attempt_id, modality, decision, reason_code)
                        VALUES (?, 'FACE', 'ERROR', 'CRASHED'),
                               (?, 'FINGERPRINT', 'ERROR', 'CRASHED')""")
                        .params(attempt.id(), attempt.id()).update();
            } else {
                db.sql("""
                        INSERT INTO app.modality_result
                          (attempt_id, modality, decision, reason_code)
                        VALUES (?, ?, 'ERROR', 'CRASHED')""")
                        .params(attempt.id(), attempt.mode()).update();
            }
            audit.record("VERIFICATION_CRASHED", attempt.id(), null);
        });
    }

    private record Attempt(UUID id, String mode) {}
}

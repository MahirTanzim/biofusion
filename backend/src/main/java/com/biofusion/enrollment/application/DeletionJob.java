package com.biofusion.enrollment.application;

import com.biofusion.storage.SampleStore;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class DeletionJob {
    private final JdbcClient db;
    private final TransactionTemplate tx;
    private final SampleStore store;

    public DeletionJob(JdbcClient db, TransactionTemplate tx, SampleStore store) {
        this.db = db;
        this.tx = tx;
        this.store = store;
    }

    @Scheduled(fixedDelayString = "${biofusion.deletion-delay-ms:86400000}")
    public void deletePending() {
        var ids = db.sql("""
                SELECT id FROM app.enrollment
                WHERE status = 'REVOKED' AND deletion_requested_at IS NOT NULL
                  AND deleted_at IS NULL""")
                .query(UUID.class).list();
        ids.forEach(this::delete);
    }

    private void delete(UUID enrollmentId) {
        var keys = db.sql("""
                SELECT s.storage_key FROM bio.biometric_sample s
                JOIN bio.biometric_template t ON t.id = s.template_id
                WHERE t.enrollment_id = ?""")
                .param(enrollmentId).query(String.class).list();
        keys.forEach(store::delete);
        tx.executeWithoutResult(s -> {
            db.sql("""
                    DELETE FROM bio.biometric_sample
                    WHERE template_id IN (
                      SELECT id FROM bio.biometric_template WHERE enrollment_id = ?)""")
                    .param(enrollmentId).update();
            db.sql("DELETE FROM bio.biometric_template WHERE enrollment_id = ?")
                    .param(enrollmentId).update();
            db.sql("UPDATE app.enrollment SET deleted_at = now() WHERE id = ?")
                    .param(enrollmentId).update();
        });
    }
}

package com.biofusion.audit;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DbAuditRecorder implements AuditRecorder {
    private final JdbcClient db;

    public DbAuditRecorder(JdbcClient db) { this.db = db; }

    @Override
    @Transactional
    public void record(String action, UUID targetId, String reason) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        write(auth == null ? null : auth.getName(), action, "SUCCESS", targetId, reason);
    }

    @Override
    @Transactional
    public void recordAs(String username, String action, String result, UUID targetId, String reason) {
        write(username, action, result, targetId, reason);
    }

    private void write(String username, String action, String result, UUID target, String reason) {
        // one writer at a time, released when the transaction ends
        db.sql("SELECT pg_advisory_xact_lock(4201)").query((rs, n) -> 0).single();

        UUID actor = db.sql("SELECT id FROM app.app_user WHERE lower(username) = lower(?)")
                .param(username).query(UUID.class).optional().orElse(null);
        byte[] previous = db.sql("SELECT hash FROM app.audit_event ORDER BY seq DESC LIMIT 1")
                .query((rs, n) -> rs.getBytes(1)).optional().orElse(new byte[32]);
        String details = db.sql("SELECT jsonb_strip_nulls(jsonb_build_object('reason', ?::text))::text")
                .param(reason).query(String.class).single();
        var at = Instant.now().truncatedTo(ChronoUnit.MICROS);

        db.sql("""
                INSERT INTO app.audit_event
                  (occurred_at, actor_id, action, target_id, result, details, prev_hash, hash)
                VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?)""")
            .params(at.atOffset(ZoneOffset.UTC), actor, action, target, result, details, previous,
                    AuditHash.of(previous, at, actor, action, target, result, details))
            .update();
    }
}
package com.biofusion.audit;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/audit-events")
public class AuditController {
    record Event(long seq, Instant occurredAt, UUID actorId, String action, UUID targetId, String result) {}
    record Check(boolean valid, int checked, Long firstBrokenSeq) {}

    private final JdbcClient db;
    private final AuditRecorder audit;

    public AuditController(JdbcClient db, AuditRecorder audit) {
        this.db = db;
        this.audit = audit;
    }

    @GetMapping
    List<Event> list(@RequestParam(defaultValue = "0") int page,
                     @RequestParam(defaultValue = "20") int size) {
        int limit = Math.clamp(size, 1, 100);
        audit.record("AUDIT_VIEWED", null, null);
        return db.sql("SELECT * FROM app.audit_event ORDER BY seq DESC LIMIT ? OFFSET ?")
            .params(limit, (long) Math.max(page, 0) * limit)
            .query((rs, n) -> new Event(rs.getLong("seq"),
                    rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                    rs.getObject("actor_id", UUID.class), rs.getString("action"),
                    rs.getObject("target_id", UUID.class), rs.getString("result")))
            .list();
    }

    @PostMapping("/integrity-checks")
    Check verify() {
        audit.record("AUDIT_INTEGRITY_CHECKED", null, null);
        record Row(long seq, byte[] previous, byte[] hash, byte[] computed) {}
        var rows = db.sql("SELECT *, details::text AS d FROM app.audit_event ORDER BY seq")
            .query((rs, n) -> new Row(rs.getLong("seq"), rs.getBytes("prev_hash"), rs.getBytes("hash"),
                    AuditHash.of(rs.getBytes("prev_hash"),
                            rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                            rs.getObject("actor_id", UUID.class), rs.getString("action"),
                            rs.getObject("target_id", UUID.class), rs.getString("result"),
                            rs.getString("d"))))
            .list();

        byte[] expected = new byte[32];
        for (var row : rows) {
            if (!Arrays.equals(row.previous(), expected) || !Arrays.equals(row.hash(), row.computed())) {
                return new Check(false, rows.size(), row.seq());
            }
            expected = row.hash();
        }
        return new Check(true, rows.size(), null);
    }
}
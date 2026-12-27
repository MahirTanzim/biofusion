package com.biofusion.audit;

import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
class LoggingAuditRecorder implements AuditRecorder {
    public void record(String action, UUID targetId, String reason) {
        LoggerFactory.getLogger(getClass()).info("audit action={} target={}", action, targetId);
    }
}
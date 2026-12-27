package com.biofusion.audit;

import java.util.UUID;

public interface AuditRecorder {
    void record(String action, UUID targetId, String reason);
}
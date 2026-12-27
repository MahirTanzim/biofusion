package com.biofusion.audit;

import java.util.UUID;

public interface AuditRecorder {
    /** Successful action by the signed-in user. */
    void record(String action, UUID targetId, String reason);

    void recordAs(String username, String action, String result, UUID targetId, String reason);
}
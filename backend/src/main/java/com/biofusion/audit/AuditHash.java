package com.biofusion.audit;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.UUID;

final class AuditHash {
    static byte[] of(byte[] previous, Instant at, UUID actor, String action,
                     UUID target, String result, String details) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(previous);
            var text = String.join("\n", at.toString(), String.valueOf(actor), action,
                    String.valueOf(target), result, details);
            return digest.digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
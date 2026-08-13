package com.dlp.platform.zerotrust.domain;

import java.time.Instant;

/** 信任评估会话。 */
public record Session(String sessionId, String tenantId, String subject, Instant expiresAt, boolean active) {

    public boolean isValid() {
        return active && (expiresAt == null || Instant.now().isBefore(expiresAt));
    }
}

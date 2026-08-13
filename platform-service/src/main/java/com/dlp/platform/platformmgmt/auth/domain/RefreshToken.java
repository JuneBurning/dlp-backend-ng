package com.dlp.platform.platformmgmt.auth.domain;

import java.time.Instant;

/**
 * Refresh token（opaque，哈希存库，可吊销、可轮换）。
 */
public record RefreshToken(
        String id,
        String userId,
        String tenantId,
        String tokenHash,
        Instant expiresAt,
        boolean revoked,
        Instant createdAt
) {
}

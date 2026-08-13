package com.dlp.platform.ingest.domain;

import java.time.Instant;

/**
 * Agent 访问令牌。有效期 ≤24 小时（Req 1.5）。
 */
public record AgentToken(String token, String agentId, String tenantId, Instant expiresAt) {

    public boolean isExpired() {
        return expiresAt != null && Instant.now().isAfter(expiresAt);
    }
}

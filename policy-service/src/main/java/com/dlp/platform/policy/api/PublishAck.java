package com.dlp.platform.policy.api;

import java.time.Instant;

/**
 * 策略发布确认（Req 2.4）。包含策略标识、发布后版本号与状态。
 */
public record PublishAck(String policyId, int version, String status, Instant publishedAt) {

    public PublishAck {
        if (publishedAt == null) {
            publishedAt = Instant.now();
        }
    }
}

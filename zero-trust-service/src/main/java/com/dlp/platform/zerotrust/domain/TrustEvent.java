package com.dlp.platform.zerotrust.domain;

import com.dlp.platform.common.enums.TrustDecision;

import java.time.Instant;

/**
 * 信任事件（发布到 EventBus TRUST_EVENTS Topic，供 UEBA/SOAR/审计消费）。
 * evaluate/enforce 产出，承载决策/执行结果。dlp.bus.provider=kafka 时经真实 Kafka 传输。
 */
public record TrustEvent(
        String tenantId,
        String subject,
        String resource,
        String sessionId,
        TrustDecision decision,
        boolean success,
        String reason,
        Instant occurredAt
) {
    public TrustEvent {
        if (occurredAt == null) {
            occurredAt = Instant.now();
        }
    }
}

package com.dlp.platform.common.storage;

import java.time.Instant;

/**
 * 事件总线消息（Kafka 抽象）。tenantId 贯穿分区键（Req 13.4）。
 */
public record EventBusMessage(
        String topic,
        String tenantId,
        String key,
        Object payload,
        Instant publishedAt,
        long offset
) {
    public EventBusMessage {
        if (publishedAt == null) {
            publishedAt = Instant.now();
        }
    }
}

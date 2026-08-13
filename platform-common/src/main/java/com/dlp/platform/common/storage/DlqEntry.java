package com.dlp.platform.common.storage;

import java.time.Instant;

/**
 * 死信队列条目（Req 14.3/14.4）。
 * 持久化失败的事件进入 DLQ，按指数退避重试；耗尽重试后保留在 DLQ 并触发告警。
 */
public record DlqEntry(
        String id,
        String topic,
        String tenantId,
        Object payload,
        int attempts,
        Instant nextAttemptAt,
        Instant firstAttemptAt,
        String lastError
) {
    public DlqEntry {
        if (firstAttemptAt == null) {
            firstAttemptAt = Instant.now();
        }
    }
}

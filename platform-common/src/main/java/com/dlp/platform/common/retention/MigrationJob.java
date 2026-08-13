package com.dlp.platform.common.retention;

import java.time.Instant;

/**
 * 分层迁移任务（Req 16.5）。迁移失败后保留当前层、记录错误，24h 内最多重试 3 次。
 */
public record MigrationJob(
        String jobId,
        String tenantId,
        String kind,            // warm | cold
        Integer hotDays,
        Integer warmDays,
        int attempts,
        Instant nextAttemptAt,
        Instant firstAttemptAt,
        String lastError
) {
    public MigrationJob {
        if (firstAttemptAt == null) {
            firstAttemptAt = Instant.now();
        }
    }
}

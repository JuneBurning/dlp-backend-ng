package com.dlp.platform.audit.api;

import java.time.Instant;

/**
 * 导出任务确认（Req 3.5）。含导出任务标识与匹配记录数。
 */
public record ExportAck(String jobId, long matchedCount, String status, Instant createdAt) {

    public ExportAck {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}

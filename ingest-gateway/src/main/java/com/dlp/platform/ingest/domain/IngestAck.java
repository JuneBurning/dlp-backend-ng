package com.dlp.platform.ingest.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * 摄取确认应答（Req 1.3）。含成功接收事件计数与批次标识。
 */
public record IngestAck(String batchId, int receivedCount, String tenantId, String channel, Instant timestamp) {

    public IngestAck {
        if (batchId == null || batchId.isBlank()) {
            batchId = UUID.randomUUID().toString();
        }
        if (timestamp == null) {
            timestamp = Instant.now();
        }
    }
}

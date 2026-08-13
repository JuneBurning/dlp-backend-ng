package com.dlp.platform.aidr.domain;

import java.time.Instant;
import java.util.Map;

/** AI 应用访问日志（Req 10.3）。 */
public record AccessLog(String logId, String tenantId, String appId, Instant timestamp, Map<String, Object> fields) {

    public AccessLog {
        fields = fields == null ? Map.of() : Map.copyOf(fields);
        if (timestamp == null) {
            timestamp = Instant.now();
        }
    }
}

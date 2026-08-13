package com.dlp.platform.aidr.usage;

import java.time.Instant;

/**
 * AIDR 用量事件（design.md §3.10 用量统计）。一次 AI 应用交互记录。
 */
public record UsageEvent(
        String tenantId,
        String appId,
        String user,
        boolean blocked,
        boolean highRisk,
        Instant timestamp
) {
    public UsageEvent {
        if (timestamp == null) {
            timestamp = Instant.now();
        }
    }
}

package com.dlp.platform.common.tenant;

import java.time.Instant;

/**
 * 安全审计告警记录（Req 13.2）。
 * 当检测到越权访问时，1 秒内生成一条此类记录。
 */
public record SecurityAuditAlert(
        String contextTenantId,
        String targetTenantId,
        String requestId,
        Instant timestamp,
        String reason
) {
    public SecurityAuditAlert {
        if (timestamp == null) {
            timestamp = Instant.now();
        }
    }
}

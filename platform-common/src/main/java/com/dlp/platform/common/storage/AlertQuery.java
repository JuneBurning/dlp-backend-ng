package com.dlp.platform.common.storage;

import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;

import java.time.Instant;

/**
 * 告警检索查询条件（AlertStore 用）。字段均可空=不限。
 */
public record AlertQuery(
        String domain,          // XDR 域：cloud/endpoint/network（可空）
        AlertSeverity severity, // 严重程度（可空）
        AlertStatus status,     // 状态（可空）
        String ruleId,          // 规则/策略标识（可空）
        Instant from,
        Instant to,
        String text             // 全文关键词（可空）
) {
}

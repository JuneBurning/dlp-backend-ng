package com.dlp.platform.ingest.domain;

import java.time.Instant;

/**
 * Agent 摘要（列表/查询用，不含令牌哈希）。
 * 供 DLP Agent 管理页、接入组织 boundTerminals、dlp-center 扫描 targeting 使用。
 */
public record AgentSummary(
        String agentId,
        String tenantId,
        String host,
        String platform,
        String version,
        String status,            // online|offline|quarantined
        int configVersion,
        Instant enrolledAt,
        Instant lastSeen
) {
}

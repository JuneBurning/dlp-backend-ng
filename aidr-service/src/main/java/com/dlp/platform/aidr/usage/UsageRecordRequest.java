package com.dlp.platform.aidr.usage;

/** 用量事件记录请求（POST /api/aidr/usage）。tenantId 由网关 X-Tenant-Id 注入。 */
public record UsageRecordRequest(
        String appId,
        String user,
        boolean blocked,
        boolean highRisk
) {
}

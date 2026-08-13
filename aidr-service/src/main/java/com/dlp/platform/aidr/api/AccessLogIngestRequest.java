package com.dlp.platform.aidr.api;

import java.util.Map;

/**
 * AI 访问日志摄取请求（POST /api/aidr/logs，对接摄取管道）。
 * 同时驱动日志落库（AidrStore.putLog）与用量统计记录（UsageStatsService.record）。
 * tenantId 由网关 X-Tenant-Id 注入（不信任 body）。
 */
public record AccessLogIngestRequest(
        String appId,
        String user,
        String action,
        String risk,         // low|medium|high|critical
        boolean blocked,
        boolean highRisk,
        Map<String, Object> extra   // prompt/response/ip/dept/tokens 等富字段
) {
}

package com.dlp.platform.compliance.report.api;

import java.util.List;

/**
 * 报表域 API 模型（对齐前端 compliance.ts：ReportTemplate/ReportJob/ReportHistoryItem/ReportSubscription + 请求）。
 * 时间字段以 ISO-8601 字符串暴露给前端；后端实体用 Instant。
 */
public final class ReportApi {

    private ReportApi() {
    }

    public record ReportTemplate(
            String id,
            String name,
            String description,
            String category,
            List<String> applicableRegulations,
            String lastGeneratedAt,
            List<String> format,
            int estimatedPages
    ) {
    }

    public record ReportJob(
            String jobId,
            String status,            // pending|running|completed|failed
            int progress,
            String startedAt,
            String templateId,
            String format,
            String downloadUrl
    ) {
    }

    public record ReportHistoryItem(
            String id,
            String templateId,
            String templateName,
            String name,
            String generatedAt,
            String generatedBy,
            String size,
            String format,
            String status,            // completed|failed
            String downloadUrl,
            String category
    ) {
    }

    public record ReportSubscription(
            String id,
            String templateId,
            String templateName,
            String cron,
            String cronLabel,
            List<String> recipients,
            String format,
            boolean enabled,
            String createdAt,
            String lastSentAt,
            String nextSendAt
    ) {
    }

    /** 生成报表请求（POST /dlp/reports/generate）。 */
    public record GenerateReportRequest(
            String templateId,
            String format,
            TimeRange timeRange,
            List<String> departments
    ) {
        public record TimeRange(String start, String end) {
        }
    }

    /** 创建/更新订阅请求（POST|PUT /dlp/reports/subscriptions）。 */
    public record SubscriptionRequest(
            String templateId,
            String cron,
            String cronLabel,
            List<String> recipients,
            String format,
            Boolean enabled
    ) {
    }
}

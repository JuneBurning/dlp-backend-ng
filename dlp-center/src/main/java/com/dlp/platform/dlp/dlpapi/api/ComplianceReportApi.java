package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * DLP 合规报表 DTO（对接 apps/web-antd/src/api/dlp/compliance.ts + external-submission.ts）。
 * 报表导出 = ObjectStore（MinIO）；SLA 聚合 = TimeSeriesStore（ClickHouse）；订阅 = JPA（PostgreSQL）。
 */
public final class ComplianceReportApi {

    private ComplianceReportApi() {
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
            String status,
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
            String status,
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

    public record SlaTrendPoint(String date, double mttd, double mtta, double mttr) {
    }

    public record SlaFunnelStage(String stage, long count, double percentage) {
    }

    public record SlaTop10Policy(int rank, String policyName, long triggerCount, long blockedCount, double alertRate) {
    }

    public record SlaSummary(double avgMttd, double avgMtta, double avgMttr, double disposalRate,
                             double slaBreachRate, long totalAlerts, long closedAlerts) {
    }

    public record SlaStats(List<SlaTrendPoint> trend, List<SlaFunnelStage> funnel,
                           List<SlaTop10Policy> top10Policies, SlaSummary summary) {
    }

    public record GenerateReportParams(
            String templateId, String format, TimeRange timeRange, List<String> departments) {
    }

    public record TimeRange(String start, String end) {
    }

    public record SubscriptionCreateParams(
            String templateId, String cron, String cronLabel,
            List<String> recipients, String format, Boolean enabled) {
    }

    public record ListResult<T>(List<T> items, long total) {
    }
}

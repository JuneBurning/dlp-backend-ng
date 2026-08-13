package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * DLP 事件 DTO（对接 apps/web-antd/src/api/dlp/dlp-events.ts + ai-evidence-analysis.ts）。
 * 事件即 Alert（design.md §3.4：ES 检索）；rich 字段由服务从 Alert 派生+种子富化。
 */
public final class DlpEventApi {

    private DlpEventApi() {
    }

    public record DlpEvent(
            String id,
            String title,
            String severity,
            String priority,
            String channel,
            String status,
            String sourceUser,
            String sourceUserId,
            String destination,
            List<String> dataTypes,
            String policyName,
            double riskScore,
            int alertCount,
            int evidenceCount,
            String aiSummary,
            String assignee,
            String impactScope,
            String lastAction,
            List<String> tags,
            String confidence,
            String createdAt,
            String updatedAt
    ) {
    }

    public record DlpEventStats(long total, long open, long investigating, long closed, double avgHandleMinutes) {
    }

    public record DlpEventListResponse(
            List<DlpEvent> items,
            List<DlpEvent> list,
            int page,
            int pageSize,
            DlpEventStats stats,
            long total
    ) {
    }

    public record DlpEventActionPayload(String action, String assignee) {
    }

    public record DlpEventBatchPayload(String action, String assignee, List<String> ids) {
    }

    public record DlpBatchActionPayload(String action, String assignee, List<String> ids, String resolution) {
    }

    public record DlpBatchActionResult(int succeededCount, int failedCount, List<String> failedIds) {
    }

    public record EventEvidence(String id, String type, String detail) {
    }

    public record RelatedEvent(String id, String title) {
    }

    public record DataFlowContext(String channel, String from, String to) {
    }

    public record InvestigationWorkbench(
            String eventId,
            List<EventEvidence> evidence,
            List<RelatedEvent> relatedEvents,
            List<DataFlowContext> dataFlowContext
    ) {
    }

    public record DlpEventClosePayload(String resolution) {
    }

    public record DlpEventCloseResult(String id, boolean success) {
    }

    // ---- AI 证据分析 ----

    public record DlpAiEvidenceAnalysisResponse(
            String eventId,
            String verdict,
            String conclusion,
            double confidence,
            double riskScore,
            String intentSummary,
            String recommendedDecision
    ) {
    }

    public record DlpAiEvidenceRecommendationPayload(
            String decision,
            String threatType,
            String leakageResult,
            List<String> evidenceActions,
            List<String> actions,
            String note
    ) {
    }
}

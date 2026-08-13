package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * 告警工作流 DTO（对接 apps/web-antd/src/api/dlp/alert-workflow.ts）。
 * 工作台/SLA/分组/时间线/评论/关闭 = JPA（PostgreSQL 案例管理）。
 */
public final class AlertWorkflowApi {

    private AlertWorkflowApi() {
    }

    public record AlertGroup(
            String id, String title, String severity, String ruleName, int memberCount,
            String firstTime, String lastTime, List<String> entities, String status,
            String aggregationKey
    ) {
    }

    public record AlertGroupMember(
            String id, String severity, String title, String user, String hostname,
            String source, String time, String status, String ruleName
    ) {
    }

    public record AlertGroupDetail(
            String id, String title, String severity, String ruleName, int memberCount,
            String firstTime, String lastTime, List<String> entities, String status,
            String aggregationKey, List<AlertGroupMember> members
    ) {
    }

    public record AlertTimeline(
            String id, String type, String operator, String operatorAvatar,
            String content, List<String> mentions, String time
    ) {
    }

    public record AlertComment(
            String id, String author, String authorAvatar, String content,
            List<String> mentions, String time
    ) {
    }

    public record DisposalReport(
            String summary, String rootCause, String steps, String conclusion, String ticketId
    ) {
    }

    public record SlaStats(
            double mttd, double mtta, double mttr, double disposalRate,
            double mttdTrend, double mttaTrend, double mttrTrend, double disposalRateTrend
    ) {
    }

    public record WorkbenchAlert(
            String id, String title, String severity, String slaDeadline,
            long slaRemainingMinutes, String assignedAt, String assignee
    ) {
    }

    public record AnalystWorkload(String analyst, String avatar, int pendingCount, int resolvedToday) {
    }

    public record WorkbenchData(SlaStats slaStats, List<WorkbenchAlert> myAlerts, List<AnalystWorkload> teamWorkload) {
    }

    public record GroupStats(long totalGroups, long openGroups, long totalAlerts,
                             double aggregationRate, long reducedAlerts) {
    }

    public record AlertGroupListResult(List<AlertGroup> items, long total, GroupStats stats) {
    }

    public record AssignPayload(String assignee) {
    }

    public record TransferPayload(String transferTo, String reason) {
    }

    public record CommentPayload(String content, List<String> mentions) {
    }

    public record TimelineResult(List<AlertTimeline> items) {
    }
}

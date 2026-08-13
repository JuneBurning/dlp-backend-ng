package com.dlp.platform.platformmgmt.auth.api;

import java.util.List;

/**
 * 审计日志 DTO（对接 apps/web-antd/src/api/dlp/user-mgmt-ext.ts）。
 */
public final class AuditLogApi {

    private AuditLogApi() {
    }

    /** 列表项；beforeSnapshot/afterSnapshot 为已解析的对象（JSON）或 null。 */
    public record AuditLogEntryDto(
            String id,
            String time,
            String operator,
            String operatorIp,
            String operationType,
            String operationTarget,
            String result,
            String errorMessage,
            Object beforeSnapshot,
            Object afterSnapshot,
            String sessionId,
            String userAgent
    ) {
    }

    public record AuditLogListResult(
            List<AuditLogEntryDto> items,
            long total,
            int page,
            int pageSize
    ) {
    }

    public record AuditLogStatsTrend(List<String> dates, List<Long> successCounts, List<Long> failureCounts) {
    }

    public record AuditLogTypeDistribution(String type, String label, long count, double percentage) {
    }

    public record AuditLogRiskyOperator(
            String operator,
            long highRiskCount,
            long failureCount,
            double failureRate,
            double riskScore,
            String lastActiveAt
    ) {
    }

    public record AuditLogStats(
            long totalCount,
            long failureCount,
            double failureRate,
            long highRiskCount,
            long activeOperatorCount,
            long anomalyUserCount,
            AuditLogStatsTrend trend,
            List<AuditLogTypeDistribution> typeDistribution,
            List<AuditLogRiskyOperator> topRiskyOperators
    ) {
    }
}

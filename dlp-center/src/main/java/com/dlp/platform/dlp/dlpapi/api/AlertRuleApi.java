package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;
import java.util.Map;

/**
 * 告警规则 DTO（对接 apps/web-antd/src/api/dlp/alert-rules.ts）。
 * 规则 CRUD = JPA（PostgreSQL）。嵌套字段（sources/tags/conditionGroup/actions/scope/
 * governance/threshold/timeWindow/mitreMappings/validation）以解析后的 Object 返回，Jackson 回写为原 JSON。
 */
public final class AlertRuleApi {

    private AlertRuleApi() {
    }

    /** 告警规则（字段对齐前端 AlertRule）。 */
    public record AlertRule(
            String id, String name, String description, String type, String severity,
            String lifecycle, boolean enabled, int version, int hitCount,
            Object sources, Object tags, Object conditionGroup, Object actions, Object scope,
            Object governance, Object threshold, Object timeWindow, Object mitreMappings,
            Object validation, String createdBy, String lastUpdatedBy,
            String createdAt, String lastUpdated
    ) {
    }

    public record RuleVersion(String changedAt, String changedBy, String changeSummary,
                              String changeType, Object snapshot, int version) {
    }

    public record AlertRuleTestResult(int estimatedAlerts, String expectedAction,
                                      String falsePositiveRate, List<String> matchedSignals,
                                      String recommendation, String timeRange) {
    }

    public record AlertRuleStats(long total, long enabled, Map<String, Long> byType,
                                 Map<String, Long> bySource, Map<String, Long> byLifecycle) {
    }

    public record AlertRuleListResponse(List<AlertRule> items, long total, int page, int pageSize,
                                        AlertRuleStats stats) {
    }

    public record CreateAlertRulePayload(
            String name, String description, String type, String severity, String lifecycle,
            boolean enabled, Object sources, Object tags, Object conditionGroup, Object actions,
            Object scope, Object governance, Object threshold, Object timeWindow,
            Object mitreMappings, Object validation
    ) {
    }

    public record UpdateAlertRulePayload(CreateAlertRulePayload payload) {
    }

    public record BatchTogglePayload(List<String> ids, boolean enabled) {
    }

    public record BatchDeletePayload(List<String> ids) {
    }

    public record ExportPayload(List<String> ids) {
    }

    public record ImportPayload(List<CreateAlertRulePayload> rules) {
    }

    public record BatchOperationResult(int success, int failed) {
    }

    public record ImportResult(int imported, int skipped, List<String> errors) {
    }

    public record ExportResult(List<AlertRule> data, String exportedAt, int total) {
    }
}

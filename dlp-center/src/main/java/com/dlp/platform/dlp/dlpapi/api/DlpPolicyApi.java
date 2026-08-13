package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;
import java.util.Map;

/**
 * DLP 策略 DTO（对接 apps/web-antd/src/api/dlp/policies.ts）。
 * 列表响应同时含 items 与 list（前端 res.list ?? res.items）。
 * actions/conditions/scope 以 JSON 字符串返回（与 mock toBackendPolicy 一致；TS 允许 string）。
 */
public final class DlpPolicyApi {

    private DlpPolicyApi() {
    }

    /** 策略（后端形态字段；含 name/type/mode 等原始别名以兼容前端两种读法）。 */
    public record DlpPolicy(
            String id,
            String name,
            String policyName,
            String type,
            String policyType,
            String subType,
            String mode,
            String policyMode,
            String dataCategory,
            String action,
            String actions,
            String conditions,
            String scope,
            String description,
            Integer status,
            Boolean enabled,
            Integer priority,
            Integer triggerCount,
            Integer currentVersion,
            String createdAt,
            String updatedAt
    ) {
    }

    public record DlpPolicyPayload(
            String policyName,
            String policyType,
            String policyMode,
            String description,
            String actions,
            String conditions,
            String scope,
            String dataCategory,
            String action,
            Integer priority,
            Integer status
    ) {
    }

    public record DlpPolicyStats(
            long total,
            long enabled,
            long disabled,
            long totalTriggers,
            Map<String, Long> byType
    ) {
    }

    public record DlpPolicyListResponse(
            List<DlpPolicy> items,
            List<DlpPolicy> list,
            int pageNum,
            int pageSize,
            DlpPolicyStats stats,
            long total
    ) {
    }

    public record DlpPolicyTemplate(
            String id,
            String name,
            String description,
            String group,
            String scene,
            String shortLabel,
            String subtitle,
            String standard,
            List<String> coverage,
            List<String> highlights,
            String badge,
            String downloadName,
            Boolean isFavorite
    ) {
    }

    public record DlpPolicyVersion(
            Integer version,
            String id,
            String versionId,
            String policyId,
            String publishedAt,
            String publishedBy,
            String snapshot,
            String changeLog,
            String comment,
            Integer hitCount,
            String status
    ) {
    }

    public record DlpPolicyActionContext(
            List<Map<String, String>> historyItems,
            List<Map<String, String>> impactRows,
            List<Map<String, String>> importChecks,
            List<PolicyRow> policyRows,
            List<Map<String, String>> templateFields,
            List<Map<String, String>> versionDiffs
    ) {
    }

    public record PolicyRow(String id, String name, String status, int users) {
    }

    public record DlpPolicyBatchStatusPayload(List<String> ids, String targetStatus) {
    }

    public record DlpPolicyImportPayload(DlpPolicyPayload policy, List<DlpPolicyPayload> policies) {
    }

    public record VersionListResult(List<DlpPolicyVersion> items, long total) {
    }
}

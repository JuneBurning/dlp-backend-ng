package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * DLP 检测规则 DTO（对接 apps/web-antd/src/api/dlp/detection-rules.ts）。
 * 规则 CRUD = JPA（PostgreSQL）；规则测试 = PolicyRuleMatcher（Flink 抽象）+ 正则。
 * 嵌套 JSON 字段（contextRules/exclusionRules/scope/testStats/validators）以解析后的 Object 返回。
 */
public final class DetectionRuleApi {

    private DetectionRuleApi() {
    }

    public record DetectionRule(
            String id, String name, String type, String groupId, String severity, boolean enabled,
            String pattern, String description, double confidence,
            Object contextRules, Object exclusionRules, int hitCount, String createdAt,
            String lifecycle, Object scope, Object testStats, String updatedAt, String updatedBy,
            Object validators, String version
    ) {
    }

    public record RuleGroup(String id, String name, int ruleCount) {
    }

    public record MatchResult(int start, int end, String value, String context,
                              Double confidence, String detector, Boolean exclusionHit, String ruleId) {
    }

    public record RuleTestResult(double confidence, String explanation, boolean matched,
                                 int matchCount, List<MatchResult> matches,
                                 List<String> triggeredContextRules, List<String> triggeredExclusionRules) {
    }

    public record RuleVersion(String id, String ruleId, String version, String lifecycle,
                              String changeLog, String createdAt, String createdBy) {
    }

    public record RuleException(String id, String ruleId, String pattern, String reason,
                                String createdAt, String createdBy, String expiresAt) {
    }

    public record RuleListStats(long total, long enabled, long keywordCount, long regexCount,
                                long identifierCount, long published, long testing) {
    }

    public record RuleListResponse(List<DetectionRule> items, long total, int page, int pageSize, RuleListStats stats) {
    }

    public record CreateRulePayload(String name, String type, String groupId, String severity,
                                    String pattern, String description, Double confidence,
                                    Object contextRules, Object exclusionRules, String lifecycle,
                                    Object scope, Object validators) {
    }

    public record UpdateRulePayload(String name, String type, String groupId, String severity,
                                    String pattern, String description, Boolean enabled, Double confidence,
                                    Object contextRules, Object exclusionRules, String lifecycle,
                                    Object scope, Object validators) {
    }

    public record TestRulePayload(String ruleId, String pattern, String type, String testText) {
    }

    public record GroupListResult(List<RuleGroup> items, long total) {
    }

    public record VersionListResult(List<RuleVersion> items, long total) {
    }
}

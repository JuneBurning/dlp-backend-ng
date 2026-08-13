package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * DLP 扫描规则包 DTO（对接 apps/web-antd/src/api/dlp/scan-rules.ts）。
 * 规则包 CRUD = JPA（PostgreSQL）；规则测试 = PolicyRuleMatcher（Flink 抽象）；导出 = BLOB。
 * 嵌套字段（rules/approval/compatibleEngines/dataSources/lastTestResult/rollout/triggerActions）以解析后的 Object 返回。
 */
public final class ScanRuleApi {

    private ScanRuleApi() {
    }

    public record RulePack(
            String id, String name, String description, String category, String status, String version,
            Object rules, Object approval, Object compatibleEngines, Object dataSources,
            String sensitivityLevel, String falsePositiveStrategy, Object lastTestResult,
            String logicMode, String publishedVersion, Object rollout, Object triggerActions,
            String schedule, String createdAt, String updatedAt, String createdBy,
            String publishedAt, int hitCount7d, double accuracy
    ) {
    }

    public record RuleVersion(String id, String rulePackId, String version, String changeLog,
                              String status, String createdAt, String createdBy,
                              String approvedBy, String approvedAt) {
    }

    public record CreateRulePackPayload(
            String name, String description, String category, Object rules, Object dataSources,
            String sensitivityLevel, String falsePositiveStrategy, String logicMode,
            Object triggerActions, String schedule
    ) {
    }

    public record UpdateRulePackPayload(
            String name, String description, String category, Object rules, Object dataSources,
            String sensitivityLevel, String falsePositiveStrategy, String logicMode,
            Object triggerActions, String schedule, String status, String version
    ) {
    }

    public record TestResult(double confidence, double falsePositiveRate, boolean passed,
                             String testedAt, List<String> matchedRules) {
    }

    public record RulePackListResponse(List<RulePack> items, long total) {
    }

    public record RuleVersionListResponse(List<RuleVersion> items, long total) {
    }
}

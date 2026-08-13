package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * DLP 策略模拟 DTO（对接 apps/web-antd/src/api/dlp/simulate.ts）。
 * 模拟回放用 PolicyRuleMatcher（Flink 抽象）对样本事件匹配策略 conditions。
 */
public final class DlpSimulateApi {

    private DlpSimulateApi() {
    }

    public record StartSimulationPayload(String datasetType, TimeRange timeRange, Double sampleRate) {
    }

    public record TimeRange(String start, String end) {
    }

    public record SimulationTask(String taskId, String status, int progress, int processedCount, int totalCount) {
    }

    public record SimHit(String id, String fileName, String filePath, String triggerRule,
                         String severity, String action, String user, String timestamp) {
    }

    public record PolicyConflict(String conflictPolicyId, String conflictPolicyName, String type,
                                 String description, String severity) {
    }

    public record Comparison(int added, int removed, int unchanged) {
    }

    public record SimulationReport(
            String taskId,
            String policyId,
            int hitCount,
            double hitRate,
            double falsePositiveRate,
            int affectedUsers,
            List<SimHit> hits,
            Comparison comparison,
            List<PolicyConflict> conflicts
    ) {
    }

    public record PolicyVersion(int version, String versionId, String publishedAt,
                                String publishedBy, String comment, int hitCount, String status) {
    }

    public record PublishPolicyPayload(String comment, String publishedBy) {
    }
}

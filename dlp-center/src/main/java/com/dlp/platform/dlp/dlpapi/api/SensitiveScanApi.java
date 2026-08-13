package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * DLP 敏感扫描 DTO（对接 apps/web-antd/src/api/dlp/sensitive-scan.ts）。
 * 任务/发现 CRUD = JPA（PostgreSQL，design.md §3.4）；证据 = ObjectStore（MinIO）；
 * 数据血缘 = GraphStore；SSE = EventBus + SseEmitter；发现洞察 = 计算结论。
 * 分页用 {list,pageNum,pageSize,total,totalPages}（前端 normalizePageResult）。
 */
public final class SensitiveScanApi {

    private SensitiveScanApi() {
    }

    public record PageResult<T>(List<T> list, int pageNum, int pageSize, long total, int totalPages) {
    }

    public record SensitiveScanTask(
            String id, String name, String status, String executionMode, String strategyMode,
            String evidenceMode, String rulePackId, String rulePackVersion,
            List<String> pathScopes, List<String> fileTypes, List<String> excludePatterns,
            int progress, int targetCount, int completedTargetCount,
            long scannedFiles, long scannedBytes, int findingCount, int highRiskFindingCount,
            Long totalFiles, Long totalBytes, Integer maxFileSizeMb, Integer maxConcurrency,
            Integer reportIntervalSec, String cron, String scheduleAt, String startedAt,
            String finishedAt, String lastProgressAt, Long lastProgressSeq,
            String createdBy, String createdAt,
            Long etaMs, Long scanRateBytesPerSec, Integer retryCount, Integer maxRetryCount,
            String nextRunAt, String lastRunAt, String parentTaskId, Integer runCount,
            Integer runNo, String lastErrorMessage
    ) {
    }

    public record CreateSensitiveScanTaskPayload(
            String name, String executionMode, String strategyMode, String evidenceMode,
            String rulePackId, String rulePackVersion, List<String> pathScopes,
            List<String> fileTypes, List<String> excludePatterns,
            Integer maxFileSizeMb, Integer maxConcurrency, Integer reportIntervalSec,
            String cron, String scheduleAt, String createdBy, String tenantId,
            List<String> agentIds
    ) {
    }

    public record SensitiveScanTargetProgress(
            String taskId, String agentId, String status, int progress, int errorCount,
            int findingCount, long scannedFiles, long scannedBytes, Long etaMs,
            Long lastProgressSeq, String lastProgressAt, String currentPath,
            String hostname, Long totalFiles, Long totalBytes, Long scanRateBytesPerSec,
            String message, String updatedAt
    ) {
    }

    public record SensitiveScanFinding(
            String id, String taskId, String agentId, String category, double confidence,
            String evidenceRef, String fileHash, String filePath, Long fileSize,
            String ruleId, String ruleName, String severity, String maskedSnippet, String foundAt
    ) {
    }

    public record ScanResultRecord(
            String id, String asset, String classificationLabel, double confidence,
            String dataSource, String evidence, String explanation, String governanceAction,
            String lastSeen, String level, String lineage, String location, String owner,
            String rule, String ruleId, String sensitiveType, String status
    ) {
    }

    public record ScanResultLibrarySummary(long total, long highSensitive, long pendingReview, long mapped) {
    }

    public record SensitiveScanStreamEvent(String type, String taskId, Object payload) {
    }

    // ---- Finding Insight ----

    public record EvidenceHighlight(int start, int end) {
    }

    public record MatchedEvidence(String fieldName, String fieldValue, List<EvidenceHighlight> highlights,
                                  boolean contextTruncated) {
    }

    public record DetectorContribution(String detector, int contribution) {
    }

    public record DetectionLineage(String detectionRule, String classificationLabel,
                                   String sensitivityLevel, String governanceAction) {
    }

    public record FindingAssetContext(String assetPath, String detectionRuleVersion,
                                      String applicableContext, String exclusions) {
    }

    public record LineageNode(String id, String label) {
    }

    public record LineageGraph(String assetId, List<LineageNode> upstream, List<LineageNode> downstream) {
    }

    public record ComplianceMapping(String framework, String reference) {
    }

    public record RecommendedRemediationAction(String id, String label, String description) {
    }

    public record FindingInsightDetail(
            String findingId, String explanation, List<MatchedEvidence> matchedEvidence,
            int confidence, List<DetectorContribution> detectorContributions,
            DetectionLineage detectionLineage, FindingAssetContext assetContext,
            LineageGraph dataLineage, List<ComplianceMapping> complianceMappings,
            List<RecommendedRemediationAction> recommendedActions
    ) {
    }

    public record FindingRemediationResult(String actionId, boolean success) {
    }
}

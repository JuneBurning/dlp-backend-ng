package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;
import java.util.Map;

/**
 * DLP 数据分类 DTO（对接 apps/web-antd/src/api/dlp/classification.ts）。
 * 分类/标签 CRUD = JPA（PostgreSQL，design.md §3.4 数据分级分类）。
 * boundRules/matchedRules 用开放映射（DetectionRuleSummary 结构）。
 */
public final class ClassificationApi {

    private ClassificationApi() {
    }

    public record CategoryNode(
            String id, String name, String parentId, int level,
            String color, int labelCount, List<CategoryNode> children
    ) {
    }

    public record ClassificationLabel(
            String id, String name, String categoryId, String sensitivity, String color,
            List<String> ruleIds, List<Map<String, Object>> boundRules,
            int hitCount30d, String createdAt
    ) {
    }

    public record ClassificationPreviewResult(
            String category, String label, String sensitivity, String conflict,
            List<String> governanceActions, List<Map<String, Object>> matchedRules
    ) {
    }

    public record LabelStats(
            long totalCategories, long totalLabels,
            long criticalLabels, long highLabels, long mediumLabels, long lowLabels,
            long totalHits30d, ClassificationLabel labelDetail
    ) {
    }

    public record CreateCategoryPayload(String name, String parentId, String color) {
    }

    public record UpdateCategoryPayload(String name, String color, String parentId) {
    }

    public record CreateLabelPayload(String name, String categoryId, String sensitivity,
                                     String color, List<String> ruleIds) {
    }

    public record UpdateLabelPayload(String name, String categoryId, String sensitivity,
                                     String color, List<String> ruleIds) {
    }

    public record CategoryListResult(List<CategoryNode> items, long total) {
    }

    public record LabelListResult(List<ClassificationLabel> items, long total) {
    }

    public record BindRulesResult(ClassificationLabel label, String labelId,
                                 List<String> ruleIds, boolean success) {
    }
}

package com.dlp.platform.common.detection;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 策略规则匹配器。评估 ruleSpec（JSON）对单条事件的命中情况。
 * 被 policy-service（simulate）与 stream-processor（实时检测）共用，保证模拟与检测语义一致。
 * 支持条件（AND 组合）：
 * - keywords: 事件任意字段值（递归展开）含任一关键词（大小写不敏感）则命中
 * - field + value: 事件指定字段值与 value 相等（大小写不敏感）则命中
 * 无任何条件时不命中。
 */
public class PolicyRuleMatcher {

    private final ObjectMapper objectMapper;

    public PolicyRuleMatcher(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public boolean matches(String ruleSpecJson, Map<String, Object> event) {
        Map<String, Object> rule = parse(ruleSpecJson);
        boolean hasKeywordCond = rule.get("keywords") instanceof List<?> l && !l.isEmpty();
        boolean hasFieldCond = rule.containsKey("field") && rule.containsKey("value");
        if (!hasKeywordCond && !hasFieldCond) {
            return false;
        }
        boolean ok = true;
        if (hasKeywordCond) {
            @SuppressWarnings("unchecked")
            List<String> keywords = (List<String>) rule.get("keywords");
            ok = keywords.stream().anyMatch(kw -> containsKeyword(event, kw));
        }
        if (ok && hasFieldCond) {
            Object v = event.get(String.valueOf(rule.get("field")));
            ok = v != null && String.valueOf(v).equalsIgnoreCase(String.valueOf(rule.get("value")));
        }
        return ok;
    }

    /**
     * 从 ruleSpec 提取严重程度（默认 medium）。
     */
    public String severity(String ruleSpecJson) {
        Map<String, Object> rule = parse(ruleSpecJson);
        Object s = rule.get("severity");
        if (s == null) {
            return "medium";
        }
        return String.valueOf(s);
    }

    /**
     * 从 ruleSpec 提取风险评分（0-100）。未指定时按严重程度推导。
     */
    public double riskScore(String ruleSpecJson) {
        Map<String, Object> rule = parse(ruleSpecJson);
        Object score = rule.get("score");
        if (score instanceof Number n) {
            return Math.max(0, Math.min(100, n.doubleValue()));
        }
        return switch (severity(ruleSpecJson).toLowerCase()) {
            case "low" -> 25.0;
            case "high" -> 75.0;
            case "critical" -> 90.0;
            default -> 50.0;
        };
    }

    private Map<String, Object> parse(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private boolean containsKeyword(Map<String, Object> event, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return false;
        }
        String kw = keyword.toLowerCase();
        return flattenValues(event).anyMatch(val -> val != null && val.toLowerCase().contains(kw));
    }

    private Stream<String> flattenValues(Object o) {
        if (o == null) {
            return Stream.empty();
        }
        if (o instanceof Map<?, ?> m) {
            return m.values().stream().flatMap(this::flattenValues);
        }
        if (o instanceof List<?> l) {
            return l.stream().flatMap(this::flattenValues);
        }
        return Stream.of(String.valueOf(o));
    }
}

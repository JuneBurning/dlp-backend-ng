package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.CreateRulePayload;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.DetectionRule;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.MatchResult;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.RuleException;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.RuleGroup;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.RuleListResponse;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.RuleListStats;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.RuleTestResult;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.RuleVersion;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.TestRulePayload;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.UpdateRulePayload;
import com.dlp.platform.dlp.dlpapi.repository.DetectionRuleEntity;
import com.dlp.platform.dlp.dlpapi.repository.DetectionRuleJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DLP 检测规则服务（对接 /dlp/detection-rules/*）。
 * 规则 CRUD = JPA（PostgreSQL，design.md §3.4）；
 * 规则测试 = PolicyRuleMatcher（Flink 抽象，评估关键词上下文）+ Java 正则主模式匹配。
 */
@Service
public class DetectionRuleService {

    private final DetectionRuleJpaRepository repo;
    private final PolicyRuleMatcher matcher;
    private final TenantGuard guard;
    private final ObjectMapper objectMapper;

    public DetectionRuleService(DetectionRuleJpaRepository repo, PolicyRuleMatcher matcher,
                                 TenantGuard guard, ObjectMapper objectMapper) {
        this.repo = repo;
        this.matcher = matcher;
        this.guard = guard;
        this.objectMapper = objectMapper;
    }

    public RuleListResponse list(String keyword, String type, String groupId, String status,
                                 String dataSource, String lifecycle, String severity,
                                 Integer page, Integer pageSize) {
        String tenantId = guard.currentTenantId();
        List<DetectionRuleEntity> filtered = repo.findByTenantId(tenantId).stream()
                .filter(e -> keyword == null || keyword.isBlank() || contains(e.getName(), keyword) || contains(e.getDescription(), keyword))
                .filter(e -> type == null || type.isBlank() || type.equalsIgnoreCase(e.getType()))
                .filter(e -> groupId == null || groupId.isBlank() || groupId.equals(e.getGroupId()))
                .filter(e -> status == null || status.isBlank() || (status.equalsIgnoreCase("enabled") == Boolean.TRUE.equals(e.getEnabled())))
                .filter(e -> lifecycle == null || lifecycle.isBlank() || lifecycle.equalsIgnoreCase(e.getLifecycle()))
                .filter(e -> severity == null || severity.isBlank() || severity.equalsIgnoreCase(e.getSeverity()))
                .sorted(Comparator.comparing(DetectionRuleEntity::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<DetectionRule> items = filtered.stream().skip((long) (p - 1) * s).limit(s).map(this::toDto).toList();
        RuleListStats stats = new RuleListStats(
                total,
                filtered.stream().filter(e -> Boolean.TRUE.equals(e.getEnabled())).count(),
                filtered.stream().filter(e -> "keyword".equalsIgnoreCase(e.getType())).count(),
                filtered.stream().filter(e -> "regex".equalsIgnoreCase(e.getType())).count(),
                filtered.stream().filter(e -> "identifier".equalsIgnoreCase(e.getType())).count(),
                filtered.stream().filter(e -> "published".equalsIgnoreCase(e.getLifecycle())).count(),
                filtered.stream().filter(e -> "testing".equalsIgnoreCase(e.getLifecycle())).count());
        return new RuleListResponse(items, total, p, s, stats);
    }

    public DetectionRule create(CreateRulePayload payload) {
        if (payload == null || payload.name() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "name 不能为空");
        }
        DetectionRuleEntity e = new DetectionRuleEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        applyPayload(e, payload.name(), payload.type(), payload.groupId(), payload.severity(),
                payload.pattern(), payload.description(), payload.confidence(),
                payload.contextRules(), payload.exclusionRules(), payload.lifecycle(),
                payload.scope(), payload.validators());
        e.setEnabled(true);
        e.setHitCount(0);
        e.setVersion("1.0");
        e.setLifecycle(payload.lifecycle() == null ? "draft" : payload.lifecycle());
        e.setUpdatedBy("admin");
        Instant now = Instant.now();
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        repo.save(e);
        return toDto(e);
    }

    public Map<String, Object> update(String id, UpdateRulePayload payload) {
        DetectionRuleEntity e = requireOwned(id);
        if (payload != null) {
            applyPayload(e, payload.name(), payload.type(), payload.groupId(), payload.severity(),
                    payload.pattern(), payload.description(), payload.confidence(),
                    payload.contextRules(), payload.exclusionRules(), payload.lifecycle(),
                    payload.scope(), payload.validators());
            if (payload.enabled() != null) e.setEnabled(payload.enabled());
        }
        e.setUpdatedAt(Instant.now());
        repo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("id", id);
        return r;
    }

    public Map<String, Object> delete(String id) {
        DetectionRuleEntity e = requireOwned(id);
        repo.delete(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    public Map<String, Object> toggle(String id, boolean enabled) {
        DetectionRuleEntity e = requireOwned(id);
        e.setEnabled(enabled);
        e.setUpdatedAt(Instant.now());
        repo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("id", id);
        r.put("enabled", enabled);
        return r;
    }

    public RuleTestResult test(TestRulePayload payload) {
        if (payload == null || payload.testText() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "testText 不能为空");
        }
        String testText = payload.testText();
        DetectionRuleEntity rule = payload.ruleId() != null ? repo.findById(payload.ruleId()).orElse(null) : null;
        String pattern = payload.pattern() != null ? payload.pattern() : (rule != null ? rule.getPattern() : null);
        String type = payload.type() != null ? payload.type() : (rule != null ? rule.getType() : "keyword");
        String ruleId = rule != null ? rule.getId() : payload.ruleId();

        // Flink 抽象：PolicyRuleMatcher 评估关键词上下文（ruleSpec.keywords vs 事件内容）
        String keyword = "keyword".equalsIgnoreCase(type) && pattern != null ? pattern : testText;
        String ruleSpec = "{\"keywords\":[\"" + escape(keyword) + "\"]}";
        Map<String, Object> event = Map.of("content", testText, "text", testText);
        boolean contextMatch = matcher.matches(ruleSpec, event);

        // 主模式匹配（正则/关键词）
        List<MatchResult> matches = new ArrayList<>();
        boolean matched = false;
        if (pattern != null && !pattern.isBlank()) {
            if ("regex".equalsIgnoreCase(type)) {
                try {
                    Matcher m = Pattern.compile(pattern).matcher(testText);
                    while (m.find()) {
                        matches.add(new MatchResult(m.start(), m.end(), m.group(),
                                testText, 0.9, type, false, ruleId));
                        matched = true;
                    }
                } catch (Exception ignored) {
                }
            } else {
                for (String kw : pattern.split("\\|")) {
                    String k = kw.trim();
                    if (k.isEmpty()) continue;
                    int idx = testText.toLowerCase().indexOf(k.toLowerCase());
                    if (idx >= 0) {
                        matches.add(new MatchResult(idx, idx + k.length(), k,
                                testText, 0.85, type, false, ruleId));
                        matched = true;
                    }
                }
            }
        }
        return new RuleTestResult(matched ? 0.9 : 0.0, matched ? "命中 " + matches.size() + " 处" : "未命中",
                matched, matches.size(), matches,
                contextMatch ? List.of("keywords") : List.of(), List.of());
    }

    public DetectionRuleApi.GroupListResult groups() {
        String tenantId = guard.currentTenantId();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (DetectionRuleEntity e : repo.findByTenantId(tenantId)) {
            counts.merge(e.getGroupId() == null ? "default" : e.getGroupId(), 1L, Long::sum);
        }
        List<RuleGroup> items = counts.entrySet().stream()
                .map(en -> new RuleGroup(en.getKey(), groupLabel(en.getKey()), en.getValue().intValue()))
                .toList();
        return new DetectionRuleApi.GroupListResult(items, items.size());
    }

    public DetectionRuleApi.VersionListResult versions(String id) {
        requireOwned(id);
        List<RuleVersion> items = List.of(
                new RuleVersion(UUID.randomUUID().toString(), id, "1.0", "published", "初始版本", "2026-02-01T08:00:00Z", "admin"),
                new RuleVersion(UUID.randomUUID().toString(), id, "0.9", "archived", "草稿", "2026-01-20T08:00:00Z", "admin"));
        return new DetectionRuleApi.VersionListResult(items, items.size());
    }

    public RuleException createException(String id, Map<String, Object> payload) {
        requireOwned(id);
        String pattern = payload == null ? null : String.valueOf(payload.get("pattern"));
        String reason = payload == null ? null : String.valueOf(payload.get("reason"));
        String expiresAt = payload == null ? null : String.valueOf(payload.get("expiresAt"));
        return new RuleException(UUID.randomUUID().toString(), id, pattern, reason,
                Instant.now().toString(), "admin", expiresAt);
    }

    // ---- helpers ----

    private void applyPayload(DetectionRuleEntity e, String name, String type, String groupId, String severity,
                              String pattern, String description, Double confidence,
                              Object contextRules, Object exclusionRules, String lifecycle,
                              Object scope, Object validators) {
        if (name != null) e.setName(name);
        if (type != null) e.setType(type);
        if (groupId != null) e.setGroupId(groupId);
        if (severity != null) e.setSeverity(severity);
        if (pattern != null) e.setPattern(pattern);
        if (description != null) e.setDescription(description);
        if (confidence != null) e.setConfidence(confidence);
        if (contextRules != null) e.setContextRules(toJson(contextRules));
        if (exclusionRules != null) e.setExclusionRules(toJson(exclusionRules));
        if (lifecycle != null) e.setLifecycle(lifecycle);
        if (scope != null) e.setScope(toJson(scope));
        if (validators != null) e.setValidators(toJson(validators));
    }

    private DetectionRuleEntity requireOwned(String id) {
        DetectionRuleEntity e = repo.findById(id)
                .orElseThrow(() -> new NotFoundException("检测规则不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private DetectionRule toDto(DetectionRuleEntity e) {
        return new DetectionRule(
                e.getId(), e.getName(), e.getType(), e.getGroupId(), e.getSeverity(),
                Boolean.TRUE.equals(e.getEnabled()), e.getPattern(), e.getDescription(),
                e.getConfidence() == null ? 0.0 : e.getConfidence(),
                parse(e.getContextRules()), parse(e.getExclusionRules()),
                e.getHitCount() == null ? 0 : e.getHitCount(),
                e.getCreatedAt() == null ? null : e.getCreatedAt().toString(),
                e.getLifecycle(), parse(e.getScope()), parse(e.getTestStats()),
                e.getUpdatedAt() == null ? null : e.getUpdatedAt().toString(), e.getUpdatedBy(),
                parse(e.getValidators()), e.getVersion()
        );
    }

    private Object parse(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception ex) {
            return json;
        }
    }

    private String toJson(Object o) {
        if (o == null) return null;
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception ex) {
            return null;
        }
    }

    private static String groupLabel(String id) {
        return switch (id == null ? "" : id) {
            case "g-pii" -> "个人信息规则";
            case "g-fin" -> "财务数据规则";
            case "g-src" -> "源代码规则";
            case "g-net" -> "网络规则";
            default -> id;
        };
    }

    private static boolean contains(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase());
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\"", "").replace("\\", "");
    }
}

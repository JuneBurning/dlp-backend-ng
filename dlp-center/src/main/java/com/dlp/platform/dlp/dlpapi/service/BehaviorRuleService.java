package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.repository.BehaviorRuleEntity;
import com.dlp.platform.dlp.dlpapi.repository.BehaviorRuleJpaRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 行为规则服务（对接 /dlp/behavior-rules/*）。
 * 规则主体以 JSON 存 dlp_behavior_rules.rule_json；标量列冗余用于过滤/统计（design.md §3.x PostgreSQL）。
 * 前端 BehaviorRule 字段极多（含 designerConfig），故用 JSON blob 落库而非铺平建列。
 */
@Service
public class BehaviorRuleService {

    private final BehaviorRuleJpaRepository repo;
    private final TenantGuard guard;
    private final JsonSupport json;

    public BehaviorRuleService(BehaviorRuleJpaRepository repo, TenantGuard guard, JsonSupport json) {
        this.repo = repo;
        this.guard = guard;
        this.json = json;
    }

    public Map<String, Object> list(String keyword, String channel, String status,
                                    Integer page, Integer pageSize) {
        String tenantId = guard.currentTenantId();
        List<BehaviorRuleEntity> filtered = repo.findByTenantId(tenantId).stream()
                .filter(e -> keyword == null || keyword.isBlank()
                        || contains(e.getName(), keyword) || contains(str(e.getChannel()), keyword))
                .filter(e -> channel == null || channel.isBlank() || channel.equalsIgnoreCase(e.getChannel()))
                .filter(e -> status == null || status.isBlank()
                        || (status.equalsIgnoreCase("enabled") == Boolean.TRUE.equals(e.getEnabled())))
                .sorted(Comparator.comparing(BehaviorRuleEntity::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Map<String, Object>> items = filtered.stream().skip((long) (p - 1) * s).limit(s)
                .map(this::toDto).toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        r.put("total", total);
        r.put("page", p);
        r.put("pageSize", s);
        r.put("stats", stats(filtered));
        return r;
    }

    public Map<String, Object> create(Map<String, Object> payload) {
        if (payload == null || !payload.containsKey("name")) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "name 不能为空");
        }
        BehaviorRuleEntity e = new BehaviorRuleEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        applyPayload(e, payload);
        e.setHitCount(0);
        e.setEnabled(payload.get("enabled") == null || Boolean.TRUE.equals(payload.get("enabled")));
        e.setPublishStatus(str(payload.getOrDefault("publishStatus", "draft")));
        Instant now = Instant.now();
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        repo.save(e);
        return toDto(e);
    }

    public Map<String, Object> update(String id, Map<String, Object> payload) {
        BehaviorRuleEntity e = requireOwned(id);
        // 合并 rule_json：解析既有 + 覆盖 payload
        Map<String, Object> merged = json.parseMap(e.getRuleJson());
        if (merged == null) merged = new LinkedHashMap<>();
        if (payload != null) merged.putAll(payload);
        e.setRuleJson(json.toJson(merged));
        applyPayload(e, merged);
        if (payload != null && payload.get("enabled") != null) {
            e.setEnabled(Boolean.TRUE.equals(payload.get("enabled")));
        }
        if (payload != null && payload.get("publishStatus") != null) {
            e.setPublishStatus(str(payload.get("publishStatus")));
        }
        e.setUpdatedAt(Instant.now());
        repo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("success", true);
        return r;
    }

    public Map<String, Object> delete(String id) {
        BehaviorRuleEntity e = requireOwned(id);
        repo.delete(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    public Map<String, Object> toggle(String id, boolean enabled) {
        BehaviorRuleEntity e = requireOwned(id);
        e.setEnabled(enabled);
        e.setUpdatedAt(Instant.now());
        // 同步 rule_json 的 enabled
        Map<String, Object> merged = json.parseMap(e.getRuleJson());
        if (merged != null) {
            merged.put("enabled", enabled);
            e.setRuleJson(json.toJson(merged));
        }
        repo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("enabled", enabled);
        r.put("success", true);
        return r;
    }

    // ---- helpers ----

    private void applyPayload(BehaviorRuleEntity e, Map<String, Object> p) {
        if (p == null) return;
        if (p.get("name") != null) e.setName(str(p.get("name")));
        if (p.get("channel") != null) e.setChannel(str(p.get("channel")));
        if (p.get("severity") != null) e.setSeverity(str(p.get("severity")));
        if (p.get("action") != null) e.setAction(str(p.get("action")));
        if (p.get("mode") != null) e.setMode(str(p.get("mode")));
        if (p.get("priority") != null) e.setPriority(str(p.get("priority")));
        // 整体 JSON 主体
        if (e.getRuleJson() == null || p.containsKey("designerConfig")) {
            e.setRuleJson(json.toJson(p));
        }
    }

    private BehaviorRuleEntity requireOwned(String id) {
        BehaviorRuleEntity e = repo.findById(id)
                .orElseThrow(() -> new NotFoundException("行为规则不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    /** 规则 DTO = rule_json 解析结果 + 标量列覆盖（列为准）。 */
    @SuppressWarnings("unchecked")
    private Map<String, Object> toDto(BehaviorRuleEntity e) {
        Map<String, Object> dto = json.parseMap(e.getRuleJson());
        if (dto == null) dto = new LinkedHashMap<>();
        else dto = new LinkedHashMap<>(dto);
        dto.put("id", e.getId());
        dto.put("name", e.getName());
        dto.put("channel", e.getChannel());
        dto.put("severity", e.getSeverity());
        dto.put("action", e.getAction());
        dto.put("mode", e.getMode());
        dto.put("priority", e.getPriority());
        dto.put("enabled", Boolean.TRUE.equals(e.getEnabled()));
        dto.put("publishStatus", e.getPublishStatus());
        dto.put("hitCount", e.getHitCount() == null ? 0 : e.getHitCount());
        dto.put("createdAt", e.getCreatedAt() == null ? null : e.getCreatedAt().toString());
        dto.put("lastUpdated", e.getUpdatedAt() == null ? null : e.getUpdatedAt().toString());
        dto.put("lastPublishedAt", e.getLastPublishedAt() == null ? "" : e.getLastPublishedAt().toString());
        return dto;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> stats(List<BehaviorRuleEntity> list) {
        long enabled = list.stream().filter(e -> Boolean.TRUE.equals(e.getEnabled())).count();
        long published = list.stream().filter(e -> "published".equalsIgnoreCase(e.getPublishStatus())).count();
        long draft = list.stream().filter(e -> "draft".equalsIgnoreCase(e.getPublishStatus())).count();
        long highSeverity = list.stream().filter(e -> "critical".equalsIgnoreCase(e.getSeverity())
                || "high".equalsIgnoreCase(e.getSeverity())).count();
        long pendingExceptions = 0;
        long validationWarnings = 0;
        Map<String, Long> channels = new LinkedHashMap<>();
        for (String c : List.of("device", "email", "file", "im", "network", "process", "screen")) channels.put(c, 0L);
        for (BehaviorRuleEntity e : list) {
            if (e.getChannel() != null) channels.merge(e.getChannel().toLowerCase(), 1L, Long::sum);
            Map<String, Object> rule = json.parseMap(e.getRuleJson());
            if (rule != null) {
                Object ex = rule.get("exceptionRequests");
                if (ex instanceof List<?> l) {
                    for (Object o : l) {
                        if (o instanceof Map<?, ?> m && "pending".equals(m.get("status"))) pendingExceptions++;
                    }
                }
                Object vc = rule.get("validationCases");
                if (vc instanceof List<?> l) {
                    for (Object o : l) {
                        if (o instanceof Map<?, ?> m && !"pass".equals(m.get("status"))) validationWarnings++;
                    }
                }
            }
        }
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("total", (long) list.size());
        s.put("enabled", enabled);
        s.put("published", published);
        s.put("draft", draft);
        s.put("highSeverity", highSeverity);
        s.put("pendingExceptions", pendingExceptions);
        s.put("validationWarnings", validationWarnings);
        s.put("channels", channels);
        return s;
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
    private static boolean contains(String hay, String needle) { return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase()); }
    private static String str2(Object o) { return o == null ? null : String.valueOf(o); }
}

package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.AlertRule;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.AlertRuleListResponse;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.AlertRuleStats;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.AlertRuleTestResult;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.BatchDeletePayload;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.BatchOperationResult;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.BatchTogglePayload;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.CreateAlertRulePayload;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.ExportResult;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.ImportPayload;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.ImportResult;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.RuleVersion;
import com.dlp.platform.dlp.dlpapi.repository.AlertRuleEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertRuleJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.AlertRuleVersionEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertRuleVersionJpaRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 告警规则服务（对接 /dlp/alert-rules/*）。CRUD = JPA（PostgreSQL）。
 * 版本快照 = dlp_alert_rule_versions；create/update/lifecycle/toggle/rollback 均落版本记录。
 */
@Service
public class AlertRuleService {

    private final AlertRuleJpaRepository repo;
    private final AlertRuleVersionJpaRepository versionRepo;
    private final TenantGuard guard;
    private final JsonSupport json;

    public AlertRuleService(AlertRuleJpaRepository repo, AlertRuleVersionJpaRepository versionRepo,
                            TenantGuard guard, JsonSupport json) {
        this.repo = repo;
        this.versionRepo = versionRepo;
        this.guard = guard;
        this.json = json;
    }

    public AlertRuleListResponse list(String keyword, String type, String severity, String source,
                                      String lifecycle, String status, Integer page, Integer pageSize) {
        String tenantId = guard.currentTenantId();
        List<AlertRuleEntity> filtered = repo.findByTenantId(tenantId).stream()
                .filter(e -> keyword == null || keyword.isBlank()
                        || contains(e.getName(), keyword) || contains(e.getDescription(), keyword))
                .filter(e -> type == null || type.isBlank() || type.equalsIgnoreCase(e.getType()))
                .filter(e -> severity == null || severity.isBlank() || severity.equalsIgnoreCase(e.getSeverity()))
                .filter(e -> lifecycle == null || lifecycle.isBlank() || lifecycle.equalsIgnoreCase(e.getLifecycle()))
                .filter(e -> source == null || source.isBlank() || contains(json.toJson(e.getSources()), source))
                .filter(e -> status == null || status.isBlank()
                        || (status.equalsIgnoreCase("enabled") == Boolean.TRUE.equals(e.getEnabled())))
                .sorted(Comparator.comparing(AlertRuleEntity::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<AlertRule> items = filtered.stream().skip((long) (p - 1) * s).limit(s).map(this::toDto).toList();
        AlertRuleStats stats = new AlertRuleStats(
                total,
                filtered.stream().filter(e -> Boolean.TRUE.equals(e.getEnabled())).count(),
                countBy(filtered, AlertRuleEntity::getType),
                countBy(filtered, AlertRuleEntity::getSeverity),
                countBy(filtered, AlertRuleEntity::getLifecycle));
        return new AlertRuleListResponse(items, total, p, s, stats);
    }

    public AlertRule detail(String id) {
        return toDto(requireOwned(id));
    }

    public AlertRule create(CreateAlertRulePayload payload) {
        if (payload == null || payload.name() == null || payload.name().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "name 不能为空");
        }
        AlertRuleEntity e = new AlertRuleEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        applyPayload(e, payload);
        e.setEnabled(payload.enabled() || Boolean.TRUE.equals(payload.enabled()));
        e.setVersion(1);
        e.setHitCount(0);
        e.setLifecycle(payload.lifecycle() == null ? "draft" : payload.lifecycle());
        e.setCreatedBy("admin");
        e.setLastUpdatedBy("admin");
        Instant now = Instant.now();
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        repo.save(e);
        versionRepo.save(newVersion(e, "created", "规则创建"));
        return toDto(e);
    }

    public Map<String, Object> update(String id, CreateAlertRulePayload payload) {
        AlertRuleEntity e = requireOwned(id);
        if (payload != null) applyPayload(e, payload);
        e.setLastUpdatedBy("admin");
        e.setUpdatedAt(Instant.now());
        e.setVersion((e.getVersion() == null ? 0 : e.getVersion()) + 1);
        repo.save(e);
        versionRepo.save(newVersion(e, "updated", "规则更新"));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("success", true);
        return r;
    }

    public Map<String, Object> delete(String id) {
        AlertRuleEntity e = requireOwned(id);
        repo.delete(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    public Map<String, Object> toggle(String id, boolean enabled) {
        AlertRuleEntity e = requireOwned(id);
        e.setEnabled(enabled);
        e.setUpdatedAt(Instant.now());
        e.setVersion((e.getVersion() == null ? 0 : e.getVersion()) + 1);
        repo.save(e);
        versionRepo.save(newVersion(e, "status_changed", enabled ? "启用" : "停用"));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("enabled", enabled);
        r.put("success", true);
        return r;
    }

    public Map<String, Object> changeLifecycle(String id, String lifecycle) {
        AlertRuleEntity e = requireOwned(id);
        e.setLifecycle(lifecycle);
        e.setUpdatedAt(Instant.now());
        e.setVersion((e.getVersion() == null ? 0 : e.getVersion()) + 1);
        repo.save(e);
        versionRepo.save(newVersion(e, "status_changed", "生命周期：" + lifecycle));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("lifecycle", lifecycle);
        r.put("success", true);
        return r;
    }

    public AlertRuleTestResult test(String id, String timeRange) {
        AlertRuleEntity e = requireOwned(id);
        String range = (timeRange == null || timeRange.isBlank()) ? "24h" : timeRange;
        int estimated = e.getHitCount() == null ? 0 : e.getHitCount();
        Map<String, Object> actions = json.parseMap(e.getActions());
        String expectedAction = "monitor";
        Object first = actions == null ? null : (actions.get("0") != null ? actions.get("0") : actions);
        if (first instanceof Map<?, ?> m && m.get("type") != null) {
            expectedAction = String.valueOf(m.get("type"));
        }
        Map<String, Object> validation = json.parseMap(e.getValidation());
        String fpr = validation == null ? "n/a" : String.valueOf(validation.getOrDefault("falsePositiveRate", "n/a"));
        List<String> matchedSignals = new ArrayList<>();
        List<String> sources = json.parseStringList(e.getSources());
        matchedSignals.addAll(sources);
        Map<String, Object> cg = json.parseMap(e.getConditionGroup());
        if (cg != null && cg.get("conditions") instanceof List<?> conds) {
            for (Object c : conds) {
                if (c instanceof Map<?, ?> cm && cm.get("field") != null) {
                    matchedSignals.add(String.valueOf(cm.get("field")));
                }
            }
        }
        String recommendation = "published".equalsIgnoreCase(e.getLifecycle())
                ? "建议维持" + e.getSeverity() + "级别" + ("critical".equalsIgnoreCase(e.getSeverity()) ? "，可考虑阻断" : "")
                : "建议在测试环境验证后再发布";
        return new AlertRuleTestResult(estimated, expectedAction, fpr, matchedSignals, recommendation, range);
    }

    public List<RuleVersion> versions(String id) {
        requireOwned(id);
        return versionRepo.findByRuleId(id).stream()
                .sorted(Comparator.comparing(AlertRuleVersionEntity::getVersion, Comparator.reverseOrder()))
                .map(this::toVersionDto).toList();
    }

    public AlertRule rollback(String id, int version) {
        AlertRuleEntity e = requireOwned(id);
        AlertRuleVersionEntity target = versionRepo.findByRuleId(id).stream()
                .filter(v -> v.getVersion() != null && v.getVersion() == version)
                .findFirst()
                .orElseThrow(() -> new NotFoundException("版本不存在：" + version));
        Map<String, Object> snapshot = json.parseMap(target.getSnapshot());
        if (snapshot != null) {
            applyMap(e, snapshot);
        }
        e.setVersion((e.getVersion() == null ? 0 : e.getVersion()) + 1);
        e.setUpdatedAt(Instant.now());
        repo.save(e);
        versionRepo.save(newVersion(e, "updated", "回滚至版本 " + version));
        return toDto(e);
    }

    public BatchOperationResult batchToggle(BatchTogglePayload payload) {
        if (payload == null || payload.ids() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "ids 不能为空");
        }
        int success = 0;
        int failed = 0;
        for (String id : payload.ids()) {
            try {
                AlertRuleEntity e = requireOwned(id);
                e.setEnabled(payload.enabled());
                e.setUpdatedAt(Instant.now());
                repo.save(e);
                versionRepo.save(newVersion(e, "status_changed", payload.enabled() ? "批量启用" : "批量停用"));
                success++;
            } catch (Exception ex) {
                failed++;
            }
        }
        return new BatchOperationResult(success, failed);
    }

    public BatchOperationResult batchDelete(BatchDeletePayload payload) {
        if (payload == null || payload.ids() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "ids 不能为空");
        }
        int success = 0;
        int failed = 0;
        for (String id : payload.ids()) {
            try {
                AlertRuleEntity e = requireOwned(id);
                repo.delete(e);
                success++;
            } catch (Exception ex) {
                failed++;
            }
        }
        return new BatchOperationResult(success, failed);
    }

    public ExportResult exportRules(List<String> ids) {
        String tenantId = guard.currentTenantId();
        List<AlertRuleEntity> all = repo.findByTenantId(tenantId);
        List<AlertRuleEntity> picked = (ids == null || ids.isEmpty())
                ? all
                : all.stream().filter(e -> ids.contains(e.getId())).toList();
        List<AlertRule> data = picked.stream().map(this::toDto).toList();
        return new ExportResult(data, Instant.now().toString(), data.size());
    }

    public ImportResult importRules(ImportPayload payload) {
        if (payload == null || payload.rules() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "rules 不能为空");
        }
        int imported = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();
        for (CreateAlertRulePayload p : payload.rules()) {
            try {
                create(p);
                imported++;
            } catch (Exception ex) {
                skipped++;
                errors.add(ex.getMessage());
            }
        }
        return new ImportResult(imported, skipped, errors);
    }

    // ---- helpers ----

    private void applyPayload(AlertRuleEntity e, CreateAlertRulePayload p) {
        if (p.name() != null) e.setName(p.name());
        if (p.description() != null) e.setDescription(p.description());
        if (p.type() != null) e.setType(p.type());
        if (p.severity() != null) e.setSeverity(p.severity());
        if (p.lifecycle() != null) e.setLifecycle(p.lifecycle());
        if (p.sources() != null) e.setSources(json.toJson(p.sources()));
        if (p.tags() != null) e.setTags(json.toJson(p.tags()));
        if (p.conditionGroup() != null) e.setConditionGroup(json.toJson(p.conditionGroup()));
        if (p.actions() != null) e.setActions(json.toJson(p.actions()));
        if (p.scope() != null) e.setScope(json.toJson(p.scope()));
        if (p.governance() != null) e.setGovernance(json.toJson(p.governance()));
        if (p.threshold() != null) e.setThreshold(json.toJson(p.threshold()));
        if (p.timeWindow() != null) e.setTimeWindow(json.toJson(p.timeWindow()));
        if (p.mitreMappings() != null) e.setMitreMappings(json.toJson(p.mitreMappings()));
        if (p.validation() != null) e.setValidation(json.toJson(p.validation()));
    }

    /** 把部分快照 Map 应用到实体（仅认已知标量字段）。 */
    @SuppressWarnings("unchecked")
    private void applyMap(AlertRuleEntity e, Map<String, Object> snapshot) {
        if (snapshot == null) return;
        if (snapshot.get("name") instanceof String n) e.setName(n);
        if (snapshot.get("description") instanceof String d) e.setDescription(d);
        if (snapshot.get("type") instanceof String t) e.setType(t);
        if (snapshot.get("severity") instanceof String s) e.setSeverity(s);
        if (snapshot.get("lifecycle") instanceof String l) e.setLifecycle(l);
        if (snapshot.get("enabled") instanceof Boolean b) e.setEnabled(b);
        if (snapshot.get("sources") != null) e.setSources(json.toJson(snapshot.get("sources")));
        if (snapshot.get("tags") != null) e.setTags(json.toJson(snapshot.get("tags")));
        if (snapshot.get("conditionGroup") != null) e.setConditionGroup(json.toJson(snapshot.get("conditionGroup")));
        if (snapshot.get("actions") != null) e.setActions(json.toJson(snapshot.get("actions")));
        if (snapshot.get("scope") != null) e.setScope(json.toJson(snapshot.get("scope")));
        if (snapshot.get("governance") != null) e.setGovernance(json.toJson(snapshot.get("governance")));
        if (snapshot.get("threshold") != null) e.setThreshold(json.toJson(snapshot.get("threshold")));
        if (snapshot.get("timeWindow") != null) e.setTimeWindow(json.toJson(snapshot.get("timeWindow")));
        if (snapshot.get("mitreMappings") != null) e.setMitreMappings(json.toJson(snapshot.get("mitreMappings")));
        if (snapshot.get("validation") != null) e.setValidation(json.toJson(snapshot.get("validation")));
    }

    private AlertRuleEntity requireOwned(String id) {
        AlertRuleEntity e = repo.findById(id)
                .orElseThrow(() -> new NotFoundException("告警规则不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private AlertRule toDto(AlertRuleEntity e) {
        return new AlertRule(
                e.getId(), e.getName(), e.getDescription(), e.getType(), e.getSeverity(),
                e.getLifecycle(), Boolean.TRUE.equals(e.getEnabled()),
                e.getVersion() == null ? 1 : e.getVersion(),
                e.getHitCount() == null ? 0 : e.getHitCount(),
                json.parse(e.getSources()), json.parse(e.getTags()),
                json.parse(e.getConditionGroup()), json.parse(e.getActions()),
                json.parse(e.getScope()), json.parse(e.getGovernance()),
                json.parse(e.getThreshold()), json.parse(e.getTimeWindow()),
                json.parse(e.getMitreMappings()), json.parse(e.getValidation()),
                e.getCreatedBy(), e.getLastUpdatedBy(),
                e.getCreatedAt() == null ? null : e.getCreatedAt().toString(),
                e.getUpdatedAt() == null ? null : e.getUpdatedAt().toString()
        );
    }

    private RuleVersion toVersionDto(AlertRuleVersionEntity v) {
        return new RuleVersion(
                v.getChangedAt() == null ? null : v.getChangedAt().toString(),
                v.getChangedBy(), v.getChangeSummary(), v.getChangeType(),
                json.parse(v.getSnapshot()), v.getVersion() == null ? 0 : v.getVersion());
    }

    private AlertRuleVersionEntity newVersion(AlertRuleEntity e, String changeType, String summary) {
        AlertRuleVersionEntity v = new AlertRuleVersionEntity();
        v.setId(UUID.randomUUID().toString());
        v.setTenantId(e.getTenantId());
        v.setRuleId(e.getId());
        v.setVersion(e.getVersion() == null ? 1 : e.getVersion());
        v.setChangeType(changeType);
        v.setChangeSummary(summary);
        v.setChangedBy("admin");
        v.setChangedAt(Instant.now());
        // 快照：存当前实体的关键可序列化字段
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("name", e.getName());
        snapshot.put("description", e.getDescription());
        snapshot.put("type", e.getType());
        snapshot.put("severity", e.getSeverity());
        snapshot.put("lifecycle", e.getLifecycle());
        snapshot.put("enabled", e.getEnabled());
        v.setSnapshot(json.toJson(snapshot));
        return v;
    }

    private static java.util.Map<String, Long> countBy(List<AlertRuleEntity> list,
                                                       java.util.function.Function<AlertRuleEntity, String> key) {
        Map<String, Long> m = new LinkedHashMap<>();
        for (AlertRuleEntity e : list) {
            String k = key.apply(e);
            m.merge(k == null ? "unknown" : k, 1L, Long::sum);
        }
        return m;
    }

    private static boolean contains(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase());
    }
}

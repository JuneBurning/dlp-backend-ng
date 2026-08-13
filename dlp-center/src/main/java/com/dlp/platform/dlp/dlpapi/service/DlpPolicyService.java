package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.enums.PolicyStatus;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicy;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicyActionContext;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicyBatchStatusPayload;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicyImportPayload;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicyPayload;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicyStats;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicyTemplate;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicyVersion;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.PolicyRow;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.VersionListResult;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyEntity;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyVersionEntity;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyVersionJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DLP 策略服务（对接 /dlp/policies*）。
 * 关系型 CRUD 落 H2（design.md §3.2 PostgreSQL）；发布时经 EventBus 发布策略更新
 *（Kafka 抽象，POLICY_UPDATES topic，stream-processor 热加载）。
 */
@Service
public class DlpPolicyService {

    private static final Logger log = LoggerFactory.getLogger(DlpPolicyService.class);

    private final DlpPolicyJpaRepository repo;
    private final DlpPolicyVersionJpaRepository versionRepo;
    private final EventBus eventBus;
    private final TenantGuard guard;
    private final ObjectMapper objectMapper;

    public DlpPolicyService(DlpPolicyJpaRepository repo, DlpPolicyVersionJpaRepository versionRepo,
                            EventBus eventBus, TenantGuard guard, ObjectMapper objectMapper) {
        this.repo = repo;
        this.versionRepo = versionRepo;
        this.eventBus = eventBus;
        this.guard = guard;
        this.objectMapper = objectMapper;
    }

    public DlpPolicyApi.DlpPolicyListResponse list(Integer page, Integer pageSize, String keyword, String type, String mode) {
        String tenantId = guard.currentTenantId();
        List<DlpPolicyEntity> filtered = repo.findByTenantId(tenantId).stream()
                .filter(e -> keyword == null || keyword.isBlank()
                        || contains(e.getPolicyName(), keyword) || contains(e.getDescription(), keyword))
                .filter(e -> type == null || type.isBlank() || type.equalsIgnoreCase(e.getPolicyType()))
                .filter(e -> mode == null || mode.isBlank() || mode.equalsIgnoreCase(e.getPolicyMode()))
                .sorted(Comparator.comparing(DlpPolicyEntity::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : pageSize;
        if (s <= 0) s = 20;
        List<DlpPolicy> items = filtered.stream().skip((long) (p - 1) * s).limit(s).map(this::toDto).toList();
        return new DlpPolicyApi.DlpPolicyListResponse(items, items, p, s, stats(filtered), total);
    }

    public DlpPolicy detail(String id) {
        String tenantId = guard.currentTenantId();
        return repo.findById(id).filter(e -> e.getTenantId().equals(tenantId))
                .map(this::toDto).orElse(null);
    }

    public DlpPolicy create(DlpPolicyPayload payload) {
        DlpPolicyEntity e = new DlpPolicyEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        applyPayload(e, payload);
        e.setStatus(payload != null && payload.status() != null ? payload.status() : 1);
        e.setEnabled(e.getStatus() == 1);
        e.setTriggerCount(0);
        e.setCurrentVersion(1);
        Instant now = Instant.now();
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        repo.save(e);
        log.info("创建策略 tenantId={} id={}", e.getTenantId(), e.getId());
        return toDto(e);
    }

    public DlpPolicy update(String id, DlpPolicyPayload payload) {
        DlpPolicyEntity e = requireOwned(id);
        applyPayload(e, payload);
        if (payload != null && payload.status() != null) {
            e.setStatus(payload.status());
            e.setEnabled(payload.status() == 1);
        }
        e.setUpdatedAt(Instant.now());
        repo.save(e);
        return toDto(e);
    }

    public Map<String, Object> delete(String id) {
        DlpPolicyEntity e = requireOwned(id);
        repo.delete(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("id", id);
        return r;
    }

    public DlpPolicy enable(String id) {
        DlpPolicyEntity e = requireOwned(id);
        e.setStatus(1);
        e.setEnabled(true);
        e.setUpdatedAt(Instant.now());
        repo.save(e);
        return toDto(e);
    }

    public DlpPolicy disable(String id) {
        DlpPolicyEntity e = requireOwned(id);
        e.setStatus(0);
        e.setEnabled(false);
        e.setUpdatedAt(Instant.now());
        repo.save(e);
        return toDto(e);
    }

    public DlpPolicy clone(String id, String policyName) {
        DlpPolicyEntity src = requireOwned(id);
        DlpPolicyEntity e = new DlpPolicyEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        e.setPolicyName(policyName != null && !policyName.isBlank() ? policyName : src.getPolicyName() + " (副本)");
        e.setDescription(src.getDescription());
        e.setPolicyType(src.getPolicyType());
        e.setPolicyMode(src.getPolicyMode());
        e.setDataCategory(src.getDataCategory());
        e.setAction(src.getAction());
        e.setActions(src.getActions());
        e.setConditions(src.getConditions());
        e.setScope(src.getScope());
        e.setPriority(src.getPriority());
        e.setStatus(0);
        e.setEnabled(false);
        e.setTriggerCount(0);
        e.setCurrentVersion(1);
        Instant now = Instant.now();
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        repo.save(e);
        return toDto(e);
    }

    public Map<String, Object> publish(String id, String changeLog) {
        DlpPolicyEntity e = requireOwned(id);
        int newVersion = (e.getCurrentVersion() == null ? 0 : e.getCurrentVersion()) + 1;
        e.setCurrentVersion(newVersion);
        e.setUpdatedAt(Instant.now());
        repo.save(e);

        // 版本快照
        DlpPolicyVersionEntity v = new DlpPolicyVersionEntity();
        v.setId(UUID.randomUUID().toString());
        v.setPolicyId(e.getId());
        v.setTenantId(e.getTenantId());
        v.setVersion(newVersion);
        v.setChangeLog(changeLog);
        v.setSnapshot(toJson(toDto(e)));
        v.setPublishedBy(currentOperator());
        v.setPublishedAt(Instant.now());
        v.setStatus("active");
        versionRepo.save(v);
        // 既有 active 版本归档
        versionRepo.findByPolicyId(e.getId()).stream()
                .filter(x -> !x.getId().equals(v.getId()) && "active".equalsIgnoreCase(x.getStatus()))
                .forEach(x -> { x.setStatus("archived"); versionRepo.save(x); });

        // Kafka 抽象：发布平台内核 Policy（含 channel+keywords ruleSpec）到 POLICY_UPDATES，
        // 供 flink-jobs 规则引擎广播态热加载并匹配 agent 遥测（design.md §3.2 policy-updates topic）
        eventBus.publish(Topics.POLICY_UPDATES, e.getTenantId(), e.getId(), toBusPolicy(e));

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", v.getId());
        r.put("policyId", e.getId());
        r.put("version", newVersion);
        r.put("publishedAt", v.getPublishedAt().toString());
        r.put("publishedBy", v.getPublishedBy());
        r.put("changeLog", changeLog);
        return r;
    }

    public Map<String, Object> rollback(String id, Integer targetVersion, String changeLog) {
        DlpPolicyEntity e = requireOwned(id);
        if (targetVersion == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "targetVersion 不能为空");
        }
        DlpPolicyVersionEntity v = versionRepo.findByPolicyId(e.getId()).stream()
                .filter(x -> x.getVersion() == targetVersion)
                .findFirst().orElseThrow(() -> new NotFoundException("版本不存在：" + targetVersion));
        e.setCurrentVersion(targetVersion);
        e.setUpdatedAt(Instant.now());
        repo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("policyId", e.getId());
        r.put("targetVersion", targetVersion);
        r.put("changeLog", changeLog);
        r.put("rolledBackAt", v.getPublishedAt().toString());
        return r;
    }

    public VersionListResult versions(String id) {
        requireOwned(id);
        List<DlpPolicyVersion> items = versionRepo.findByPolicyId(id).stream()
                .sorted(Comparator.comparing(DlpPolicyVersionEntity::getVersion).reversed())
                .map(this::toVersionDto).toList();
        return new VersionListResult(items, items.size());
    }

    public Map<String, Object> batchStatus(DlpPolicyBatchStatusPayload payload) {
        if (payload == null || payload.ids() == null || payload.ids().isEmpty()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "ids 不能为空");
        }
        String tenantId = guard.currentTenantId();
        boolean enabled = "enabled".equalsIgnoreCase(payload.targetStatus());
        int success = 0;
        List<String> failed = new ArrayList<>();
        for (String id : payload.ids()) {
            var opt = repo.findById(id).filter(e -> e.getTenantId().equals(tenantId));
            if (opt.isPresent()) {
                DlpPolicyEntity e = opt.get();
                e.setStatus(enabled ? 1 : 0);
                e.setEnabled(enabled);
                e.setUpdatedAt(Instant.now());
                repo.save(e);
                success++;
            } else {
                failed.add(id);
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", success);
        r.put("failed", failed.size());
        r.put("failedIds", failed);
        r.put("targetStatus", payload.targetStatus());
        return r;
    }

    public Map<String, Object> exportPolicy(String id) {
        DlpPolicy p = detail(id);
        if (p == null) {
            throw new NotFoundException("策略不存在：" + id);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("policy", p);
        r.put("exportedAt", Instant.now().toString());
        r.put("formatVersion", "1.0");
        return r;
    }

    public Map<String, Object> importPolicies(DlpPolicyImportPayload payload) {
        int count = 0;
        if (payload != null) {
            if (payload.policy() != null) {
                create(payload.policy());
                count++;
            }
            if (payload.policies() != null) {
                for (DlpPolicyPayload p : payload.policies()) {
                    create(p);
                    count++;
                }
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("imported", count);
        r.put("success", true);
        return r;
    }

    public java.util.List<DlpPolicyTemplate> templates(String group, String keyword) {
        List<DlpPolicyTemplate> all = List.of(
                tpl("tpl-1", "财务数据外发防护模板", "compliance", "财务数据保护", "GDPR/等保", "财务", "覆盖财务部外发全通道",
                        List.of("邮件", "IM", "网络上传"), List.of("阻断+告警", "审批流转", "水印溯源")),
                tpl("tpl-2", "源代码防泄露模板", "data", "源代码保护", "企业自研", "源代码", "防止代码外泄",
                        List.of("浏览器上传", "USB", "IM文件"), List.of("仓库白名单", "关键词检测", "Git监控")),
                tpl("tpl-3", "PII 个人信息保护模板", "compliance", "个人信息", "PIPL/GDPR", "PII", "身份证/银行卡/手机号检测",
                        List.of("全通道"), List.of("正则匹配", "加密脱敏", "告警")),
                tpl("tpl-4", "USB 设备管控模板", "role", "设备管控", "企业策略", "USB", "移动存储管控",
                        List.of("USB读写"), List.of("白名单", "审计", "阻断")),
                tpl("tpl-5", "AI 输入审计模板", "data", "AI安全", "企业AI策略", "AI", "审计AI模型输入",
                        List.of("AI对话"), List.of("敏感词检测", "Prompt注入防护", "告警")),
                tpl("tpl-6", "邮件外发审计模板", "role", "邮件审计", "企业策略", "邮件", "邮件外发监控",
                        List.of("邮件发送"), List.of("附件检测", "正文检测", "审批"))
        );
        return all.stream()
                .filter(t -> group == null || group.isBlank() || group.equalsIgnoreCase(t.group()))
                .filter(t -> keyword == null || keyword.isBlank()
                        || contains(t.name(), keyword) || contains(t.description(), keyword))
                .toList();
    }

    public DlpPolicyActionContext actionContext(String id) {
        requireOwned(id);
        return new DlpPolicyActionContext(
                List.of(row("time", "2026-03-10 10:00", "operator", "admin", "action", "publish", "version", "3")),
                List.of(row("channel", "email", "affectedUsers", "86", "blockRate", "12%")),
                List.of(row("check", "JSON格式校验", "result", "通过"),
                        row("check", "引用规则存在性", "result", "通过")),
                List.of(new PolicyRow(id, "当前策略", "published", 86),
                        new PolicyRow("p-009", "关联策略-IM", "draft", 120)),
                List.of(row("field", "policyName", "type", "string", "required", "是"),
                        row("field", "policyMode", "type", "enum", "required", "是")),
                List.of(row("version", "v2→v3", "change", "priority 80→100", "diff", "+阻断优先级"))
        );
    }

    // ---- helpers ----

    private DlpPolicyStats stats(List<DlpPolicyEntity> all) {
        long enabled = all.stream().filter(e -> e.getStatus() != null && e.getStatus() == 1).count();
        long triggers = all.stream().mapToInt(e -> e.getTriggerCount() == null ? 0 : e.getTriggerCount()).sum();
        Map<String, Long> byType = new LinkedHashMap<>();
        for (DlpPolicyEntity e : all) {
            byType.merge(e.getPolicyType() == null ? "unknown" : e.getPolicyType(), 1L, Long::sum);
        }
        return new DlpPolicyStats(all.size(), enabled, all.size() - enabled, triggers, byType);
    }

    private void applyPayload(DlpPolicyEntity e, DlpPolicyPayload p) {
        if (p == null) return;
        if (p.policyName() != null) e.setPolicyName(p.policyName());
        if (p.policyType() != null) e.setPolicyType(p.policyType());
        if (p.policyMode() != null) e.setPolicyMode(p.policyMode());
        if (p.description() != null) e.setDescription(p.description());
        if (p.actions() != null) e.setActions(p.actions());
        if (p.conditions() != null) e.setConditions(p.conditions());
        if (p.scope() != null) e.setScope(p.scope());
        if (p.dataCategory() != null) e.setDataCategory(p.dataCategory());
        if (p.action() != null) e.setAction(p.action());
        if (p.priority() != null) e.setPriority(p.priority());
    }

    private DlpPolicyEntity requireOwned(String id) {
        DlpPolicyEntity e = repo.findById(id)
                .orElseThrow(() -> new NotFoundException("策略不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private DlpPolicy toDto(DlpPolicyEntity e) {
        return new DlpPolicy(
                e.getId(),
                e.getPolicyName(), e.getPolicyName(),
                e.getPolicyType(), e.getPolicyType(), null,
                e.getPolicyMode(), e.getPolicyMode(),
                e.getDataCategory(), e.getAction(),
                e.getActions(), e.getConditions(), e.getScope(),
                e.getDescription(),
                e.getStatus(), e.getEnabled(),
                e.getPriority(), e.getTriggerCount(), e.getCurrentVersion(),
                e.getCreatedAt() == null ? null : e.getCreatedAt().toString(),
                e.getUpdatedAt() == null ? null : e.getUpdatedAt().toString()
        );
    }

    private DlpPolicyVersion toVersionDto(DlpPolicyVersionEntity v) {
        return new DlpPolicyVersion(v.getVersion(), v.getId(), v.getId(), v.getPolicyId(),
                v.getPublishedAt() == null ? null : v.getPublishedAt().toString(),
                v.getPublishedBy(), v.getSnapshot(), v.getChangeLog(), v.getChangeLog(), null, v.getStatus());
    }

    private DlpPolicyTemplate tpl(String id, String name, String group, String scene, String standard,
                                   String shortLabel, String subtitle, List<String> coverage, List<String> highlights) {
        return new DlpPolicyTemplate(id, name, subtitle, group, scene, shortLabel, subtitle, standard,
                coverage, highlights, null, name + ".json", false);
    }

    private static Map<String, String> row(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception ex) {
            return null;
        }
    }

    private static boolean contains(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase());
    }

    private String currentOperator() {
        return "admin";
    }

    /** 所有已启用 DLP 策略转为平台内核 Policy（供扫描/检测匹配用）。 */
    public List<Policy> enabledBusPolicies() {
        return repo.findAll().stream()
                .filter(e -> e.getStatus() != null && e.getStatus() == 1)
                .map(this::toBusPolicy)
                .toList();
    }

    /**
     * 把 DLP 策略实体转为平台内核 {@link Policy}（供 flink-jobs 规则引擎匹配）。
     * ruleSpec 按 dataCategory 派生关键词（PolicyRuleMatcher 按 keywords 包含命中）；
     * channel=FILE（模拟 agent 上报文件遥测，扫描/检测走 file 通道）。
     */
    public Policy toBusPolicy(DlpPolicyEntity e) {
        List<String> keywords = keywordsFor(e.getDataCategory(), e.getPolicyType());
        String severity = e.getPolicyMode() != null && e.getPolicyMode().equalsIgnoreCase("block") ? "critical" : "high";
        int score = e.getPriority() == null ? 60 : Math.max(0, Math.min(100, e.getPriority()));
        String ruleSpec = "{\"keywords\":" + toJsonArray(keywords)
                + ",\"severity\":\"" + severity + "\""
                + ",\"score\":" + score + "}";
        return new Policy(e.getId(), e.getTenantId(), Channel.FILE, ruleSpec,
                e.getCurrentVersion() == null ? 1 : e.getCurrentVersion(), PolicyStatus.PUBLISHED);
    }

    /** dataCategory → 命中关键词（模拟 agent 文件内容含这些词 → 触发检测告警）。 */
    private static List<String> keywordsFor(String dataCategory, String policyType) {
        String cat = dataCategory == null ? "" : dataCategory;
        if (cat.contains("财务") || cat.contains("预算") || cat.contains("薪酬")) {
            return List.of("财务", "报表", "预算", "薪酬", "年报");
        }
        if (cat.contains("PII") || cat.contains("个人") || cat.contains("身份证")) {
            return List.of("身份证", "手机号", "身份证号");
        }
        if (cat.contains("源代码") || cat.contains("代码") || cat.contains("密钥")) {
            return List.of("import", "public class", "package", "AKIA");
        }
        if (cat.contains("进程") || "behavior_audit".equalsIgnoreCase(policyType)) {
            return List.of("cmd", "powershell", "whoami", "curl");
        }
        if (cat.contains("网络") || cat.contains("流量")) {
            return List.of("upload", "外发", "transfer");
        }
        // 全部分类 / 兜底：覆盖常见敏感词
        return List.of("身份证", "手机号", "财务", "源代码", "AKIA");
    }

    private String toJsonArray(List<String> items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(items.get(i).replace("\"", "")).append("\"");
        }
        return sb.append("]").toString();
    }
}

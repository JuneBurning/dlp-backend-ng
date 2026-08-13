package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventQuery;
import com.dlp.platform.common.storage.EventSearchStore;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.ComplianceMapping;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.DetectionLineage;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.DetectorContribution;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.EvidenceHighlight;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.FindingAssetContext;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.FindingInsightDetail;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.FindingRemediationResult;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.LineageGraph;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.LineageNode;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.MatchedEvidence;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.PageResult;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.RecommendedRemediationAction;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.ScanResultLibrarySummary;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.ScanResultRecord;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.SensitiveScanFinding;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.SensitiveScanStreamEvent;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.SensitiveScanTargetProgress;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.SensitiveScanTask;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyEntity;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity;
import com.dlp.platform.dlp.dlpapi.repository.ScanFindingJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity;
import com.dlp.platform.dlp.dlpapi.repository.ScanTaskJpaRepository;
import com.dlp.platform.ingest.registry.AgentRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DLP 敏感扫描服务（对接 /dlp/sensitive-scan/*）。
 * 任务/发现 CRUD = JPA（PostgreSQL，design.md §3.4）；证据 = ObjectStore（MinIO）；
 * 数据血缘 = GraphStore；状态变更经 EventBus（Kafka）广播；发现洞察 = 计算结论。
 */
@Service
public class SensitiveScanService {

    private final ScanTaskJpaRepository taskRepo;
    private final ScanFindingJpaRepository findingRepo;
    private final EventBus eventBus;
    private final ObjectStore objectStore;
    private final GraphStore graphStore;
    private final EventSearchStore eventSearchStore;
    private final PolicyRuleMatcher matcher;
    private final AgentRegistry agentRegistry;
    private final DlpPolicyService policyService;
    private final TenantGuard guard;
    private final ObjectMapper objectMapper;

    public SensitiveScanService(ScanTaskJpaRepository taskRepo, ScanFindingJpaRepository findingRepo,
                                EventBus eventBus, ObjectStore objectStore, GraphStore graphStore,
                                EventSearchStore eventSearchStore, PolicyRuleMatcher matcher,
                                AgentRegistry agentRegistry, DlpPolicyService policyService,
                                TenantGuard guard, ObjectMapper objectMapper) {
        this.taskRepo = taskRepo;
        this.findingRepo = findingRepo;
        this.eventBus = eventBus;
        this.objectStore = objectStore;
        this.graphStore = graphStore;
        this.eventSearchStore = eventSearchStore;
        this.matcher = matcher;
        this.agentRegistry = agentRegistry;
        this.policyService = policyService;
        this.guard = guard;
        this.objectMapper = objectMapper;
    }

    public PageResult<SensitiveScanTask> tasks(String keyword, Integer pageNum, Integer pageSize, String status) {
        String tenantId = guard.currentTenantId();
        List<ScanTaskEntity> filtered = taskRepo.findByTenantId(tenantId).stream()
                .filter(t -> keyword == null || keyword.isBlank() || contains(t.getName(), keyword))
                .filter(t -> status == null || status.isBlank() || status.equalsIgnoreCase(t.getStatus()))
                .sorted(Comparator.comparing(ScanTaskEntity::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long total = filtered.size();
        int p = pageNum == null || pageNum <= 0 ? 1 : pageNum;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<SensitiveScanTask> list = filtered.stream().skip((long) (p - 1) * s).limit(s).map(this::toTaskDto).toList();
        int totalPages = s <= 0 ? 1 : (int) Math.ceil((double) total / s);
        return new PageResult<>(list, p, s, total, Math.max(totalPages, 1));
    }

    public SensitiveScanTask create(SensitiveScanApi.CreateSensitiveScanTaskPayload payload) {
        if (payload == null || payload.name() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "name 不能为空");
        }
        ScanTaskEntity e = new ScanTaskEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        e.setName(payload.name());
        e.setStatus("draft");
        e.setExecutionMode(payload.executionMode() == null ? "immediate" : payload.executionMode());
        e.setStrategyMode(payload.strategyMode() == null ? "full" : payload.strategyMode());
        e.setEvidenceMode(payload.evidenceMode() == null ? "summary" : payload.evidenceMode());
        e.setRulePackId(payload.rulePackId());
        e.setRulePackVersion(payload.rulePackVersion());
        e.setPathScopes(toJson(payload.pathScopes()));
        e.setFileTypes(toJson(payload.fileTypes()));
        e.setExcludePatterns(toJson(payload.excludePatterns()));
        e.setAgentIds(toJson(payload.agentIds()));
        e.setProgress(0);
        e.setTargetCount(0);
        e.setCompletedTargetCount(0);
        e.setScannedFiles(0L);
        e.setScannedBytes(0L);
        e.setFindingCount(0);
        e.setHighRiskFindingCount(0);
        e.setMaxFileSizeMb(payload.maxFileSizeMb());
        e.setMaxConcurrency(payload.maxConcurrency());
        e.setReportIntervalSec(payload.reportIntervalSec());
        e.setCron(payload.cron());
        e.setCreatedBy(payload.createdBy() == null ? "admin" : payload.createdBy());
        e.setCreatedAt(Instant.now());
        taskRepo.save(e);
        return toTaskDto(e);
    }

    public SensitiveScanTask detail(String id) {
        String tenantId = guard.currentTenantId();
        return taskRepo.findById(id).filter(t -> t.getTenantId().equals(tenantId)).map(this::toTaskDto).orElse(null);
    }

    public List<SensitiveScanTargetProgress> targets(String id) {
        ScanTaskEntity t = requireOwnedTask(id);
        // 真目标：读 AgentRegistry（真接入的 agent），按任务 agentIds 过滤（空=全部）
        List<String> wanted = parseList(t.getAgentIds());
        String tenantId = guard.currentTenantId();
        return agentRegistry.list(tenantId).stream()
                .filter(a -> wanted.isEmpty() || wanted.contains(a.agentId()))
                .map(a -> new SensitiveScanTargetProgress(
                        id, a.agentId(), t.getStatus(),
                        t.getProgress() == null ? 0 : t.getProgress(), 0,
                        t.getFindingCount() == null ? 0 : t.getFindingCount(),
                        t.getScannedFiles() == null ? 0 : t.getScannedFiles(),
                        t.getScannedBytes() == null ? 0 : t.getScannedBytes(),
                        30000L, 1L, Instant.now().toString(),
                        "/", a.host(), t.getTotalFiles(), t.getTotalBytes(), 1024L,
                        "扫描中", Instant.now().toString()))
                .toList();
    }

    public PageResult<SensitiveScanFinding> findings(String id, String keyword, String severity,
                                                    Integer pageNum, Integer pageSize) {
        requireOwnedTask(id);
        List<SensitiveScanFinding> filtered = findingRepo.findByTaskId(id).stream()
                .filter(f -> severity == null || severity.isBlank() || severity.equalsIgnoreCase(f.getSeverity()))
                .filter(f -> keyword == null || keyword.isBlank() || contains(f.getFilePath(), keyword) || contains(f.getRuleName(), keyword))
                .sorted(Comparator.comparing(ScanFindingEntity::getFoundAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::toFindingDto)
                .toList();
        long total = filtered.size();
        int p = pageNum == null || pageNum <= 0 ? 1 : pageNum;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<SensitiveScanFinding> list = filtered.stream().skip((long) (p - 1) * s).limit(s).toList();
        int totalPages = s <= 0 ? 1 : (int) Math.ceil((double) total / s);
        return new PageResult<>(list, p, s, total, Math.max(totalPages, 1));
    }

    public List<Map<String, Object>> events(String id) {
        requireOwnedTask(id);
        List<Map<String, Object>> events = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("type", i % 2 == 0 ? "task_log" : "target_progress");
            e.put("taskId", id);
            e.put("time", Instant.now().minusSeconds(50 - i * 10).toString());
            e.put("message", "扫描进度 " + (i * 20) + "%");
            e.put("progress", i * 20);
            events.add(e);
        }
        return events;
    }

    public PageResult<ScanResultRecord> library(String keyword, String level, String status,
                                                String dataSource, Double minConfidence,
                                                Integer pageNum, Integer pageSize) {
        String tenantId = guard.currentTenantId();
        List<ScanResultRecord> all = findingRepo.findByTenantId(tenantId).stream()
                .map(this::findingToLibraryRecord)
                .toList();
        List<ScanResultRecord> filtered = all.stream()
                .filter(r -> keyword == null || keyword.isBlank() || contains(r.asset(), keyword) || contains(r.rule(), keyword))
                .filter(r -> level == null || level.isBlank() || level.equalsIgnoreCase(r.level()))
                .filter(r -> status == null || status.isBlank() || status.equalsIgnoreCase(r.status()))
                .filter(r -> dataSource == null || dataSource.isBlank() || dataSource.equalsIgnoreCase(r.dataSource()))
                .filter(r -> minConfidence == null || r.confidence() >= minConfidence)
                .toList();
        long total = filtered.size();
        int p = pageNum == null || pageNum <= 0 ? 1 : pageNum;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<ScanResultRecord> list = filtered.stream().skip((long) (p - 1) * s).limit(s).toList();
        int totalPages = s <= 0 ? 1 : (int) Math.ceil((double) total / s);
        return new PageResult<>(list, p, s, total, Math.max(totalPages, 1));
    }

    public ScanResultLibrarySummary librarySummary() {
        String tenantId = guard.currentTenantId();
        List<ScanFindingEntity> all = findingRepo.findByTenantId(tenantId);
        return new ScanResultLibrarySummary(all.size(),
                all.stream().filter(f -> "critical".equalsIgnoreCase(f.getSeverity())).count(),
                all.stream().filter(f -> "high".equalsIgnoreCase(f.getSeverity())).count(),
                all.stream().filter(f -> "critical".equalsIgnoreCase(f.getSeverity())).count());
    }

    /** 真 finding → 扫描结果库记录（跨任务聚合）。 */
    private ScanResultRecord findingToLibraryRecord(ScanFindingEntity f) {
        int conf = f.getConfidence() == null ? 0 : (int) Math.round(f.getConfidence() * 100);
        String sev = f.getSeverity() == null ? "medium" : f.getSeverity();
        return new ScanResultRecord(
                f.getId(), f.getFilePath() == null ? f.getAgentId() : f.getFilePath(),
                f.getCategory() == null ? "" : f.getCategory(), conf, "file",
                f.getMaskedSnippet() == null ? "" : f.getMaskedSnippet(),
                "规则 " + (f.getRuleName() == null ? f.getRuleId() : f.getRuleName()) + " 命中",
                "critical".equalsIgnoreCase(sev) ? "阻断+加密" : "告警",
                f.getFoundAt() == null ? null : f.getFoundAt().toString(), sev,
                (f.getAgentId() == null ? "" : f.getAgentId()) + "→" + (f.getFilePath() == null ? "" : f.getFilePath()),
                "endpoint", f.getAgentId() == null ? "" : f.getAgentId(),
                f.getRuleName() == null ? "" : f.getRuleName(), f.getRuleId() == null ? "" : f.getRuleId(),
                f.getCategory() == null ? "" : f.getCategory(), "new");
    }

    public SensitiveScanTask start(String id) {
        ScanTaskEntity t = requireOwnedTask(id);
        String tenantId = guard.currentTenantId();
        t.setStatus("running");
        if (t.getStartedAt() == null) t.setStartedAt(Instant.now());
        t.setLastProgressAt(Instant.now());
        t.setProgress(0);
        taskRepo.save(t);
        // 真扫描：查 EventSearchStore 的 file 通道遥测（模拟 agent 真上报的文件内容），按已启用 DLP 策略匹配 → 真 finding
        List<String> agentIds = parseList(t.getAgentIds());
        List<Policy> policies = policyService.enabledBusPolicies();
        List<TelemetryEvent> fileEvents = eventSearchStore.search(tenantId,
                new EventQuery(Channel.FILE, null, null, null), PageRequest.of(1, 100)).getData();
        int findingCount = 0;
        int highRisk = 0;
        long scannedFiles = 0;
        long scannedBytes = 0;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (TelemetryEvent ev : fileEvents) {
            String agentId = ev.source() == null ? null : ev.source().agentId();
            if (agentIds != null && !agentIds.isEmpty() && !agentIds.contains(agentId)) continue;
            scannedFiles++;
            Object fs = ev.payload().get("fileSize");
            if (fs instanceof Number n) scannedBytes += n.longValue();
            Map<String, Object> eventMap = toEventMap(ev);
            for (Policy p : policies) {
                if (!seen.add(ev.eventId() + "+" + p.policyId())) continue;
                if (matcher.matches(p.ruleSpec(), eventMap)) {
                    String filePath = String.valueOf(ev.payload().getOrDefault("filePath", "/unknown"));
                    String content = String.valueOf(ev.payload().getOrDefault("content", ""));
                    ScanFindingEntity f = new ScanFindingEntity();
                    f.setId(UUID.randomUUID().toString());
                    f.setTaskId(id);
                    f.setTenantId(tenantId);
                    f.setAgentId(agentId);
                    f.setCategory(p.policyId());
                    f.setConfidence(matcher.riskScore(p.ruleSpec()) / 100.0);
                    f.setFilePath(filePath);
                    f.setRuleId(p.policyId());
                    f.setRuleName("DLP策略-" + p.policyId());
                    f.setSeverity(matcher.severity(p.ruleSpec()));
                    f.setMaskedSnippet(mask(content));
                    f.setFoundAt(Instant.now());
                    findingRepo.save(f);
                    findingCount++;
                    if ("critical".equalsIgnoreCase(f.getSeverity())) highRisk++;
                }
            }
        }
        int targetCount = (agentIds == null || agentIds.isEmpty())
                ? agentRegistry.list(tenantId).size() : agentIds.size();
        t.setScannedFiles(scannedFiles);
        t.setScannedBytes(scannedBytes);
        t.setFindingCount(findingCount);
        t.setHighRiskFindingCount(highRisk);
        t.setTargetCount(targetCount);
        t.setCompletedTargetCount(targetCount);
        t.setProgress(100);
        t.setStatus("completed");
        t.setFinishedAt(Instant.now());
        taskRepo.save(t);
        // EventBus：扫描完成事件（SSE 订阅 scan-progress-{id} 取真进度）
        eventBus.publish("scan-progress-" + id, tenantId, id,
                Map.of("type", "task_completed", "taskId", id, "findingCount", findingCount,
                        "scannedFiles", scannedFiles, "progress", 100));
        return toTaskDto(t);
    }

    public SensitiveScanTask pause(String id) { return transition(id, "paused", "paused", false); }
    public SensitiveScanTask resume(String id) { return transition(id, "running", "resumed", true); }
    public SensitiveScanTask cancel(String id) { return transition(id, "cancelled", "cancelled", false); }

    /** 把遥测事件展平为匹配用 Map（payload + source + labels）。 */
    private static Map<String, Object> toEventMap(TelemetryEvent ev) {
        Map<String, Object> map = new LinkedHashMap<>(ev.payload());
        if (ev.source() != null) {
            if (ev.source().agentId() != null) map.put("agentId", ev.source().agentId());
            if (ev.source().host() != null) map.put("host", ev.source().host());
            if (ev.source().user() != null) map.put("user", ev.source().user());
        }
        ev.labels().forEach((k, v) -> map.putIfAbsent(k, v));
        map.put("channel", ev.channel().getCode());
        return map;
    }

    /** 简单脱敏：保留前 4 后 4，中间掩码。 */
    private static String mask(String content) {
        if (content == null) return null;
        int len = content.length();
        if (len <= 8) return content;
        return content.substring(0, 4) + "****" + content.substring(len - 4);
    }

    public List<SensitiveScanStreamEvent> streamEvents(String id) {
        // SSE 为公共路径（无 JWT/租户上下文），用 t-default 查任务返回罐头事件（无敏感数据）
        var ctx = com.dlp.platform.common.context.TenantContextHolder.get();
        String tenantId = ctx != null ? ctx.getTenantId() : "t-default";
        ScanTaskEntity t = taskRepo.findById(id).filter(e -> e.getTenantId().equals(tenantId)).orElse(null);
        SensitiveScanTask taskDto = t != null ? toTaskDto(t) : null;
        return List.of(
                new SensitiveScanStreamEvent("connected", id, Map.of("message", "connected")),
                new SensitiveScanStreamEvent("task_updated", id, taskDto));
    }

    public FindingInsightDetail findingInsight(String findingId) {
        ScanFindingEntity f = requireOwnedFinding(findingId);
        // 对象存储：写入+读取发现证据片段（MinIO 抽象，put→ref→get）
        String snippet = f.getMaskedSnippet() == null ? "敏感内容（已脱敏）" : f.getMaskedSnippet();
        String ref = objectStore.put(f.getTenantId(), "finding-evidence/" + findingId, snippet.getBytes(StandardCharsets.UTF_8));
        byte[] evBytes = objectStore.get(ref);
        String evidence = evBytes == null ? snippet : new String(evBytes, StandardCharsets.UTF_8);
        // 图数据库：发现所属文件的数据血缘（GraphStore.lineage）
        LineageGraph lineage = buildLineage(f.getFilePath(), f.getTenantId());

        return new FindingInsightDetail(
                findingId,
                "规则 " + f.getRuleName() + " 命中文件 " + f.getFilePath() + "，置信度 " + f.getConfidence(),
                List.of(new MatchedEvidence("content", evidence,
                        List.of(new EvidenceHighlight(0, Math.min(evidence.length(), 20))), false)),
                (int) (f.getConfidence() == null ? 0 : Math.round(f.getConfidence() * 100)),
                List.of(new DetectorContribution(f.getRuleName(), 70),
                        new DetectorContribution("上下文规则", 30)),
                new DetectionLineage(f.getRuleName(), f.getCategory(), f.getSeverity(),
                        "block_alert".equals(f.getCategory()) ? "阻断" : "告警"),
                new FindingAssetContext(f.getFilePath(), "1.0", "file", "—"),
                lineage,
                List.of(new ComplianceMapping("PIPL", "第28条"), new ComplianceMapping("GDPR", "Art.5")),
                List.of(
                        new RecommendedRemediationAction("remediate-block", "阻断外发", "阻止该文件的后续外发"),
                        new RecommendedRemediationAction("remediate-quarantine", "隔离文件", "将文件移入隔离区"),
                        new RecommendedRemediationAction("remediate-notify", "通知负责人", "通知数据所有者复核")));
    }

    public FindingRemediationResult findingRemediation(String findingId, String actionId) {
        ScanFindingEntity f = requireOwnedFinding(findingId);
        // 处置结果记录到对象存储
        objectStore.put(f.getTenantId(), "remediation/" + findingId,
                ("remediation " + actionId).getBytes(StandardCharsets.UTF_8));
        return new FindingRemediationResult(actionId, true);
    }

    // ---- helpers ----

    private SensitiveScanTask transition(String id, String status, String eventLabel, boolean running) {
        ScanTaskEntity e = requireOwnedTask(id);
        e.setStatus(status);
        if (running) {
            if (e.getStartedAt() == null) e.setStartedAt(Instant.now());
            if (e.getProgress() == null || e.getProgress() == 0) e.setProgress(50);
        } else if ("cancelled".equals(status)) {
            e.setFinishedAt(Instant.now());
        }
        e.setLastProgressAt(Instant.now());
        taskRepo.save(e);
        // Kafka 抽象：发布扫描状态事件（EventBus）
        eventBus.publish(Topics.POLICY_UPDATES, e.getTenantId(), e.getId(),
                Map.of("taskId", e.getId(), "status", status, "event", eventLabel));
        return toTaskDto(e);
    }

    private LineageGraph buildLineage(String filePath, String tenantId) {
        com.dlp.platform.common.storage.LineageGraph lg = graphStore.lineage(tenantId, "file:" + (filePath == null ? "asset" : filePath), 3);
        List<LineageNode> upstream = new ArrayList<>();
        List<LineageNode> downstream = new ArrayList<>();
        for (String n : lg.nodes()) {
            upstream.add(new LineageNode(n, n));
        }
        if (upstream.isEmpty()) {
            upstream.add(new LineageNode("src-" + filePath, "采集源"));
            downstream.add(new LineageNode("dest-" + filePath, "外发目标"));
        } else {
            downstream.add(new LineageNode("dest-" + filePath, "外发目标"));
        }
        return new LineageGraph(filePath, upstream, downstream);
    }

    private List<ScanResultRecord> libraryRecords() {
        return List.of(
                rec("sr-1", "host-fin-01:/财务/薪酬.xlsx", "身份证号(PII)", 95, "file", "脱敏片段", "身份证号命中", "阻断+加密", "2026-03-10", "critical", "财务部→外部", "财务部", "张三", "身份证号检测", "dr-1", "PII", "mapped"),
                rec("sr-2", "host-rd-02:/研发/main.java", "源代码", 80, "file", "import 语句", "源代码特征命中", "告警", "2026-03-12", "high", "研发部→云盘", "研发部", "王五", "源代码特征", "dr-4", "源代码", "new"),
                rec("sr-3", "host-rd-02:/研发/config.env", "API 密钥", 96, "file", "AKIA 密钥", "API 密钥模式命中", "阻断", "2026-03-12", "critical", "研发部→公网", "研发部", "王五", "API 密钥模式", "dr-6", "密钥", "reviewing"),
                rec("sr-4", "host-fin-01:/财务/名单.csv", "手机号(PII)", 90, "file", "手机号片段", "手机号检测命中", "告警", "2026-03-10", "high", "财务部→IM", "财务部", "李四", "手机号检测", "dr-2", "PII", "mapped"),
                rec("sr-5", "host-hr-01:/HR/员工表.xlsx", "身份证号(PII)", 92, "file", "身份证号", "身份证号检测命中", "待复核", "2026-03-08", "critical", "HR部→邮箱", "HR部", "孙七", "身份证号检测", "dr-1", "PII", "reviewing"),
                rec("sr-6", "host-legal-01:/法务/合同.pdf", "财务数据", 70, "file", "预算关键词", "财务关键词命中", "放行", "2026-03-09", "medium", "法务部→归档", "法务部", "周八", "财务报表关键词", "dr-3", "财务", "suppressed"));
    }

    private static ScanResultRecord rec(String id, String asset, String label, int conf, String ds,
                                        String evidence, String explanation, String action, String lastSeen,
                                        String level, String lineage, String location, String owner,
                                        String rule, String ruleId, String sensitiveType, String status) {
        return new ScanResultRecord(id, asset, label, conf, ds, evidence, explanation, action,
                lastSeen, level, lineage, location, owner, rule, ruleId, sensitiveType, status);
    }

    private ScanTaskEntity requireOwnedTask(String id) {
        ScanTaskEntity e = taskRepo.findById(id)
                .orElseThrow(() -> new NotFoundException("扫描任务不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private ScanFindingEntity requireOwnedFinding(String id) {
        ScanFindingEntity f = findingRepo.findById(id)
                .orElseThrow(() -> new NotFoundException("发现不存在：" + id));
        guard.requireTenantMatch(f.getTenantId());
        return f;
    }

    private SensitiveScanTask toTaskDto(ScanTaskEntity e) {
        return new SensitiveScanTask(
                e.getId(), e.getName(), e.getStatus(), e.getExecutionMode(), e.getStrategyMode(),
                e.getEvidenceMode(), e.getRulePackId(), e.getRulePackVersion(),
                parseList(e.getPathScopes()), parseList(e.getFileTypes()), parseList(e.getExcludePatterns()),
                e.getProgress() == null ? 0 : e.getProgress(),
                e.getTargetCount() == null ? 0 : e.getTargetCount(),
                e.getCompletedTargetCount() == null ? 0 : e.getCompletedTargetCount(),
                e.getScannedFiles() == null ? 0 : e.getScannedFiles(),
                e.getScannedBytes() == null ? 0 : e.getScannedBytes(),
                e.getFindingCount() == null ? 0 : e.getFindingCount(),
                e.getHighRiskFindingCount() == null ? 0 : e.getHighRiskFindingCount(),
                e.getTotalFiles(), e.getTotalBytes(), e.getMaxFileSizeMb(), e.getMaxConcurrency(),
                e.getReportIntervalSec(), e.getCron(),
                e.getScheduleAt() == null ? null : e.getScheduleAt().toString(),
                e.getStartedAt() == null ? null : e.getStartedAt().toString(),
                e.getFinishedAt() == null ? null : e.getFinishedAt().toString(),
                e.getLastProgressAt() == null ? null : e.getLastProgressAt().toString(),
                30000L, e.getCreatedBy(),
                e.getCreatedAt() == null ? null : e.getCreatedAt().toString(),
                null, 1024L, 0, 3, null, null, null, null, null, null
        );
    }

    private SensitiveScanFinding toFindingDto(ScanFindingEntity f) {
        return new SensitiveScanFinding(
                f.getId(), f.getTaskId(), f.getAgentId(), f.getCategory(),
                f.getConfidence() == null ? 0.0 : f.getConfidence(),
                f.getEvidenceRef(), f.getFileHash(), f.getFilePath(), f.getFileSize(),
                f.getRuleId(), f.getRuleName(), f.getSeverity(), f.getMaskedSnippet(),
                f.getFoundAt() == null ? null : f.getFoundAt().toString()
        );
    }

    @SuppressWarnings("unchecked")
    private List<String> parseList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, List.class);
        } catch (Exception ex) {
            return List.of();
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

    private static boolean contains(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase());
    }
}

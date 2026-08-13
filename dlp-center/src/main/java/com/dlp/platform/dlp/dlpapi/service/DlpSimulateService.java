package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DlpSimulateApi;
import com.dlp.platform.dlp.dlpapi.api.DlpSimulateApi.Comparison;
import com.dlp.platform.dlp.dlpapi.api.DlpSimulateApi.PolicyConflict;
import com.dlp.platform.dlp.dlpapi.api.DlpSimulateApi.SimHit;
import com.dlp.platform.dlp.dlpapi.api.DlpSimulateApi.SimulationReport;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyEntity;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DLP 策略模拟服务（对接 /dlp/policies/{policyId}/simulate*）。
 * 回放匹配用 PolicyRuleMatcher（Flink 抽象，design.md §3.2/§4.4）对样本事件评估策略命中；
 * 发布经 EventBus（Kafka 抽象，POLICY_UPDATES topic）通知 stream 热加载。
 * 报告按 taskId 暂存内存（demo；生产由 Flink 作业产出）。
 */
@Service
public class DlpSimulateService {

    private static final Logger log = LoggerFactory.getLogger(DlpSimulateService.class);

    private final DlpPolicyJpaRepository policyRepo;
    private final PolicyRuleMatcher matcher;
    private final EventBus eventBus;
    private final TenantGuard guard;
    private final ObjectMapper objectMapper;

    private final Map<String, SimulationReport> reports = new ConcurrentHashMap<>();

    public DlpSimulateService(DlpPolicyJpaRepository policyRepo, PolicyRuleMatcher matcher,
                               EventBus eventBus, TenantGuard guard, ObjectMapper objectMapper) {
        this.policyRepo = policyRepo;
        this.matcher = matcher;
        this.eventBus = eventBus;
        this.guard = guard;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> startSimulation(String policyId, DlpSimulateApi.StartSimulationPayload payload) {
        DlpPolicyEntity p = requireOwned(policyId);
        String taskId = "sim-" + UUID.randomUUID();
        SimulationReport report = runReplay(p, taskId);
        reports.put(taskId, report);
        log.info("策略模拟 tenantId={} policyId={} taskId={} hits={}",
                p.getTenantId(), policyId, taskId, report.hitCount());
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("taskId", taskId);
        r.put("status", "completed");
        r.put("message", "模拟完成，共命中 " + report.hitCount() + " 条");
        return r;
    }

    public DlpSimulateApi.SimulationTask getProgress(String policyId, String taskId) {
        SimulationReport r = reports.get(taskId);
        if (r == null) {
            return new DlpSimulateApi.SimulationTask(taskId, "running", 0, 0, 0);
        }
        int total = r.hits().size();
        return new DlpSimulateApi.SimulationTask(taskId, "completed", 100, total, total);
    }

    public SimulationReport getReport(String policyId, String taskId) {
        SimulationReport r = reports.get(taskId);
        if (r == null) {
            throw new NotFoundException("模拟任务不存在：" + taskId);
        }
        return r;
    }

    public Map<String, Object> publish(String policyId, String taskId, DlpSimulateApi.PublishPolicyPayload payload) {
        requireOwned(policyId);
        // Kafka 抽象：发布策略更新（与 DlpPolicyService.publish 同 topic）
        eventBus.publish(Topics.POLICY_UPDATES, guard.currentTenantId(), policyId,
                Map.of("policyId", policyId, "taskId", taskId, "source", "simulate"));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("message", "策略已发布");
        r.put("policyId", policyId);
        r.put("taskId", taskId);
        r.put("publishedAt", Instant.now().toString());
        r.put("version", "v" + System.currentTimeMillis() % 1000);
        if (payload != null && payload.comment() != null) {
            r.put("comment", payload.comment());
        }
        return r;
    }

    // ---- 回放：用 PolicyRuleMatcher 评估样本事件 ----

    private SimulationReport runReplay(DlpPolicyEntity p, String taskId) {
        // 从策略 dataCategory/policyName 派生关键词规则（matcher 支持 keywords 条件）
        String keyword = deriveKeyword(p);
        String ruleSpec = "{\"keywords\":[\"" + escape(keyword) + "\"]}";
        List<Map<String, Object>> samples = sampleEvents();
        List<SimHit> hits = new ArrayList<>();
        for (Map<String, Object> ev : samples) {
            // Flink 抽象：PolicyRuleMatcher.matches(ruleSpec, event)
            if (matcher.matches(ruleSpec, ev)) {
                hits.add(toHit(ev, p));
            }
        }
        int total = samples.size();
        int hitCount = hits.size();
        double hitRate = total == 0 ? 0 : (double) hitCount / total;
        long affectedUsers = hits.stream().map(SimHit::user).distinct().count();
        return new SimulationReport(taskId, p.getId(), hitCount, hitRate, 0.05, (int) affectedUsers,
                hits, new Comparison(hitCount, 0, total - hitCount), List.of());
    }

    private String deriveKeyword(DlpPolicyEntity p) {
        if (p.getDataCategory() != null && !p.getDataCategory().isBlank()) {
            // 取分类前 2 字（如"财务数据"→"财务"），便于命中
            String c = p.getDataCategory();
            return c.length() > 2 ? c.substring(0, 2) : c;
        }
        return p.getPolicyName();
    }

    private List<Map<String, Object>> sampleEvents() {
        List<Map<String, Object>> events = new ArrayList<>();
        String[] users = {"u-alice", "u-bob", "u-carol", "u-dave"};
        String[][] samples = {
                {"/财务/年报-2026.xlsx", "财务", "email"},
                {"/财务/预算表.xlsx", "财务", "im"},
                {"/研发/source/main.java", "源代码", "browser"},
                {"/docs/身份证名单.txt", "PII", "network"},
                {"/tmp/财务-报销.pdf", "财务", "usb"},
                {"/public/readme.md", "公开", "browser"},
                {"/财务/薪酬明细.csv", "财务", "email"},
                {"/ai/prompt.log", "AI", "external_ai"},
                {"/screenshots/截屏.png", "屏幕", "screen"},
                {"/财务/合同.docx", "财务", "im"},
                {"/home/notes.txt", "个人", "device"},
                {"/财务/发票.pdf", "财务", "network"}
        };
        for (int i = 0; i < samples.length; i++) {
            Map<String, Object> ev = new LinkedHashMap<>();
            ev.put("eventId", "e-" + i);
            ev.put("filePath", samples[i][0]);
            ev.put("content", samples[i][1] + " 敏感数据");
            ev.put("channel", samples[i][2]);
            ev.put("user", users[i % users.length]);
            events.add(ev);
        }
        return events;
    }

    private SimHit toHit(Map<String, Object> ev, DlpPolicyEntity p) {
        return new SimHit(
                String.valueOf(ev.get("eventId")),
                fileName(String.valueOf(ev.get("filePath"))),
                String.valueOf(ev.get("filePath")),
                p.getPolicyName(),
                severityOf(p),
                p.getAction() == null ? "block" : p.getAction(),
                String.valueOf(ev.get("user")),
                Instant.now().toString()
        );
    }

    private DlpPolicyEntity requireOwned(String id) {
        DlpPolicyEntity e = policyRepo.findById(id)
                .orElseThrow(() -> new NotFoundException("策略不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private static String fileName(String path) {
        int idx = path.lastIndexOf('/');
        return idx >= 0 ? path.substring(idx + 1) : path;
    }

    private static String severityOf(DlpPolicyEntity p) {
        int pr = p.getPriority() == null ? 50 : p.getPriority();
        if (pr >= 90) return "critical";
        if (pr >= 70) return "high";
        if (pr >= 40) return "medium";
        return "low";
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\"", "").replace("\\", "");
    }
}

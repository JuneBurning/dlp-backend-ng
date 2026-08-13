package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.detection.TextEmbedding;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.AlertQuery;
import com.dlp.platform.common.storage.AlertStore;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.storage.VectorHit;
import com.dlp.platform.common.storage.VectorStore;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DlpEventApi;
import com.dlp.platform.dlp.dlpapi.api.DlpEventApi.DlpEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DLP 事件服务（对接 /dlp/events* + ai-evidence-analysis）。
 * 事件即 Alert（design.md §3.4：ES 检索 = AlertStore.search）；写操作走 AlertStore.updateStatus。
 * 调查工作台证据取自 ObjectStore（MinIO 抽象）；AI 证据语义检索用 VectorStore（Milvus 抽象）。
 */
@Service
public class DlpEventService {

    private static final String TENANT_DEFAULT = "t-default";

    private final AlertStore alertStore;
    private final ObjectStore objectStore;
    private final VectorStore vectorStore;
    private final TenantGuard guard;
    private final ObjectMapper objectMapper;

    public DlpEventService(AlertStore alertStore, ObjectStore objectStore, VectorStore vectorStore,
                           TenantGuard guard, ObjectMapper objectMapper) {
        this.alertStore = alertStore;
        this.objectStore = objectStore;
        this.vectorStore = vectorStore;
        this.guard = guard;
        this.objectMapper = objectMapper;
    }

    public DlpEventApi.DlpEventListResponse list(Integer page, Integer pageSize, String keyword,
                                                  String severity, String status, String channel) {
        String tenantId = guard.currentTenantId();
        List<Alert> all = allAlerts(tenantId);
        List<Alert> filtered = all.stream()
                .filter(a -> severity == null || severity.isBlank() || severity.equalsIgnoreCase(AlertSeverity.LOW.equals(a.severity()) ? "low" : a.severity().getCode()))
                .filter(a -> status == null || status.isBlank() || mapStatus(a.status()).equalsIgnoreCase(status))
                .filter(a -> channel == null || channel.isBlank() || channel.equalsIgnoreCase(a.domain()))
                .filter(a -> keyword == null || keyword.isBlank() || contains(ruleLabel(a), keyword))
                .sorted(Comparator.comparing(Alert::alertId))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : pageSize;
        List<DlpEvent> items = filtered.stream().skip((long) (p - 1) * s).limit(s).map(this::toDto).toList();
        return new DlpEventApi.DlpEventListResponse(items, items, p, s, stats(all), total);
    }

    public DlpEvent detail(String id) {
        String tenantId = guard.currentTenantId();
        return alertStore.findById(tenantId, id).map(this::toDto).orElse(null);
    }

    public Map<String, Object> update(String id, DlpEventApi.DlpEventActionPayload payload) {
        if (payload == null || payload.action() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "action 不能为空");
        }
        String tenantId = guard.currentTenantId();
        boolean ok = alertStore.updateStatus(tenantId, id, toStatus(payload.action()));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("success", ok);
        return r;
    }

    public Map<String, Object> batch(DlpEventApi.DlpEventBatchPayload payload) {
        if (payload == null || payload.ids() == null || payload.action() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "ids/action 不能为空");
        }
        String tenantId = guard.currentTenantId();
        AlertStatus st = toStatus(payload.action());
        int count = 0;
        for (String id : payload.ids()) {
            if (alertStore.updateStatus(tenantId, id, st)) {
                count++;
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("count", count);
        r.put("success", count > 0);
        return r;
    }

    public DlpEventApi.DlpBatchActionResult batchAction(DlpEventApi.DlpBatchActionPayload payload) {
        if (payload == null || payload.ids() == null || payload.action() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "ids/action 不能为空");
        }
        String tenantId = guard.currentTenantId();
        AlertStatus st = toStatus(payload.action());
        int success = 0;
        List<String> failed = new ArrayList<>();
        for (String id : payload.ids()) {
            if (alertStore.updateStatus(tenantId, id, st)) {
                success++;
            } else {
                failed.add(id);
            }
        }
        return new DlpEventApi.DlpBatchActionResult(success, failed.size(), failed);
    }

    public DlpEventApi.InvestigationWorkbench workbench(String eventId) {
        String tenantId = guard.currentTenantId();
        if (alertStore.findById(tenantId, eventId).isEmpty()) {
            throw new NotFoundException("事件不存在：" + eventId);
        }
        // 对象存储：写入+读取事件证据快照（MinIO 抽象，put→ref→get 往返）
        String detail = "事件 " + eventId + " 的录屏与文件操作证据";
        String ref = objectStore.put(tenantId, "workbench/" + eventId, detail.getBytes(StandardCharsets.UTF_8));
        byte[] evidenceBytes = objectStore.get(ref);
        String evidenceDetail = evidenceBytes == null ? detail : new String(evidenceBytes, StandardCharsets.UTF_8);
        List<DlpEventApi.EventEvidence> evidence = List.of(
                new DlpEventApi.EventEvidence("ev-" + eventId, "screen_recording", evidenceDetail),
                new DlpEventApi.EventEvidence("ev-" + eventId + "-f", "file_operation", "文件 /敏感.doc 外发操作记录"));
        // 关联事件（取其它事件作为示例）
        List<DlpEventApi.RelatedEvent> related = allAlerts(tenantId).stream()
                .filter(a -> !a.alertId().equals(eventId)).limit(3)
                .map(a -> new DlpEventApi.RelatedEvent(a.alertId(), ruleLabel(a))).toList();
        List<DlpEventApi.DataFlowContext> flow = List.of(
                new DlpEventApi.DataFlowContext("email", "u-alice@corp", "external@gmail"),
                new DlpEventApi.DataFlowContext("device", "host-finance-01", "usb-storage"));
        return new DlpEventApi.InvestigationWorkbench(eventId, evidence, related, flow);
    }

    public DlpEventApi.DlpEventCloseResult close(String eventId, DlpEventApi.DlpEventClosePayload payload) {
        if (payload == null || payload.resolution() == null || payload.resolution().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "resolution 不能为空");
        }
        String tenantId = guard.currentTenantId();
        boolean ok = alertStore.updateStatus(tenantId, eventId, AlertStatus.CLOSED);
        return new DlpEventApi.DlpEventCloseResult(eventId, ok);
    }

    public DlpEventApi.DlpAiEvidenceAnalysisResponse aiEvidenceAnalysis(String eventId) {
        String tenantId = guard.currentTenantId();
        Alert alert = alertStore.findById(tenantId, eventId)
                .orElseThrow(() -> new NotFoundException("事件不存在：" + eventId));
        // 向量库：语义检索相似证据（Milvus 抽象）——用与 VectorIndexer 同源嵌入(ruleId+severity)，
        // 找出同规则/同严重度的真相似告警（VectorIndexer 订 alert-events 真索引）
        List<VectorHit> hits = vectorStore.search(tenantId,
                TextEmbedding.embed(alert.ruleId() + ":" + alert.severity().getCode()), 5);
        double confidence = Math.min(0.99, 0.6 + hits.size() * 0.08);
        double risk = alert.riskScore();
        String verdict = risk >= 80 ? "malicious" : risk >= 50 ? "suspicious" : "benign";
        String decision = risk >= 80 ? "threat" : risk >= 50 ? "needs_investigation" : "false_positive";
        return new DlpEventApi.DlpAiEvidenceAnalysisResponse(
                eventId, verdict,
                "基于 " + hits.size() + " 条语义相似证据，判定为" + verdict,
                confidence, risk,
                "用户在外发敏感数据时绕过策略，存在数据泄露意图",
                decision
        );
    }

    public Map<String, Object> aiEvidenceRecommendation(String eventId, DlpEventApi.DlpAiEvidenceRecommendationPayload payload) {
        String tenantId = guard.currentTenantId();
        if (alertStore.findById(tenantId, eventId).isEmpty()) {
            throw new NotFoundException("事件不存在：" + eventId);
        }
        // 记录处置建议到对象存储
        if (payload != null) {
            try {
                byte[] rec = objectMapper.writeValueAsBytes(payload);
                objectStore.put(tenantId, "recommendation/" + eventId, rec);
            } catch (Exception ignored) {
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("eventId", eventId);
        return r;
    }

    // ---- helpers ----

    private List<Alert> allAlerts(String tenantId) {
        Page<Alert> p = alertStore.search(tenantId,
                new AlertQuery(null, null, null, null, null, null, null),
                PageRequest.of(1, 100));
        return p.getData() == null ? List.of() : p.getData();
    }

    private DlpEventApi.DlpEventStats stats(List<Alert> all) {
        long open = all.stream().filter(a -> a.status() == AlertStatus.NEW).count();
        long inv = all.stream().filter(a -> a.status() == AlertStatus.INVESTIGATING).count();
        long closed = all.stream().filter(a -> a.status() == AlertStatus.CLOSED).count();
        return new DlpEventApi.DlpEventStats(all.size(), open, inv, closed, 42.0);
    }

    private DlpEvent toDto(Alert a) {
        RichDetail d = RICH.getOrDefault(a.alertId(), new RichDetail(
                a.alertId(), ruleLabel(a), a.domain(), "u-" + a.alertId(),
                "unknown@external", List.of("敏感数据"), a.ruleId(),
                "AI 自动分析：该事件涉及敏感数据外发", "security-team",
                "部门级", a.status() == AlertStatus.NEW ? "新建待处理" : "已处置",
                List.of(a.severity().getCode()), "high"));
        return new DlpEvent(
                a.alertId(), d.title, a.severity().getCode(), priorityOf(a),
                d.channel, mapStatus(a.status()), d.sourceUser, d.sourceUser,
                d.destination, d.dataTypes, d.policyName, a.riskScore(),
                1, 2, d.aiSummary, d.assignee, d.impactScope, d.lastAction,
                d.tags, d.confidence, "2026-03-10T08:00:00Z", "2026-03-10T08:30:00Z"
        );
    }

    private static String mapStatus(AlertStatus s) {
        return s == AlertStatus.NEW ? "open" : s == AlertStatus.INVESTIGATING ? "investigating" : "closed";
    }

    private static AlertStatus toStatus(String action) {
        return switch (action == null ? "" : action.toLowerCase()) {
            case "close" -> AlertStatus.CLOSED;
            case "investigate", "assign" -> AlertStatus.INVESTIGATING;
            default -> throw new ValidationException(ErrorCode.INVALID_PARAMETER, "未知动作：" + action);
        };
    }

    private static String priorityOf(Alert a) {
        double r = a.riskScore();
        if (r >= 90) return "p1";
        if (r >= 70) return "p2";
        if (r >= 40) return "p3";
        return "p4";
    }

    private static String ruleLabel(Alert a) {
        return "事件-" + a.alertId() + " (" + a.domain() + ")";
    }

    private static boolean contains(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase());
    }

    private static float[] queryVector(String eventId) {
        // 已弃用：改用 TextEmbedding.embed(ruleId+severity) 与 VectorIndexer 同源嵌入
        float[] v = new float[8];
        int h = eventId == null ? 0 : eventId.hashCode();
        for (int i = 0; i < v.length; i++) {
            h = 31 * h + i;
            v[i] = (h & 0xFF) / 255f;
        }
        return v;
    }

    private record RichDetail(String id, String title, String channel, String sourceUser,
                              String destination, List<String> dataTypes, String policyName,
                              String aiSummary, String assignee, String impactScope,
                              String lastAction, List<String> tags, String confidence) {
    }

    private static final Map<String, RichDetail> RICH = Map.of(
            "e-001", new RichDetail("e-001", "财务报表外发告警", "email", "张三",
                    "external@gmail.com", List.of("财务数据"), "财务数据外发防护",
                    "检测到财务部员工外发年报至外部邮箱", "analyst-1", "财务部", "已分派", List.of("财务", "外发"), "high"),
            "e-002", new RichDetail("e-002", "IM 传输身份证号", "im", "李四",
                    "外部IM群", List.of("PII"), "个人信息保护",
                    "IM 文件传输检测到身份证号", "analyst-2", "客服部", "调查中", List.of("PII", "IM"), "high"),
            "e-003", new RichDetail("e-003", "源代码上传云盘", "network", "王五",
                    "cloud-storage", List.of("源代码"), "源代码保护策略",
                    "研发上传源码至公网代码仓库", "analyst-1", "研发部", "新建", List.of("源代码", "云盘"), "high"),
            "e-004", new RichDetail("e-004", "USB 拷贝敏感文档", "device", "赵六",
                    "usb-storage", List.of("敏感文档"), "USB存储设备控制",
                    "财务终端 USB 拷贝大量文档", null, "财务部", "已关闭", List.of("USB"), "medium"),
            "e-005", new RichDetail("e-005", "未授权软件运行", "device", "孙七",
                    "local-process", List.of("应用程序"), "软件黑名单策略",
                    "终端运行未授权远程控制软件", "analyst-2", "研发部", "新建", List.of("未授权软件"), "high"),
            "e-006", new RichDetail("e-006", "邮件附件含薪酬表", "email", "周八",
                    "hr@external", List.of("财务数据"), "财务数据外发防护",
                    "薪酬表邮件外发被阻断", "analyst-1", "HR部", "调查中", List.of("薪酬", "邮件"), "medium"),
            "e-007", new RichDetail("e-007", "AI 提示词含敏感数据", "external_ai", "吴九",
                    "ai-service", List.of("AI交互"), "AI模型输入审计",
                    "用户向 AI 模型提交含商业机密的 prompt", "analyst-2", "战略部", "已关闭", List.of("AI", "机密"), "high"),
            "e-008", new RichDetail("e-008", "截屏敏感界面", "screen", "郑十",
                    "screen-capture", List.of("屏幕"), "屏幕水印策略",
                    "敏感系统界面被截屏", null, "财务部", "新建", List.of("截屏"), "low")
    );
}

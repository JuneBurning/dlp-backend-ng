package com.dlp.platform.xdr.xdrapi.service;

import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.storage.AlertStore;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.xdr.xdrapi.repository.XdrDataEntity;
import com.dlp.platform.xdr.xdrapi.repository.XdrDataRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * XDR 种子与中间件装载器（design.md §3.5 / §3.13 XDR 行）。
 * - 用 Map 字面量构建 18 类数据，经 ObjectMapper 序列化为 payload 写入 xdr_data 表（幂等）。
 * - 装载中间件抽象（design §3.13）：
 *   · AlertStore(ES●)        ← realtime 告警；供既有 /api/xdr/alerts/query 读取
 *   · EventBus(Kafka●)       ← 发布 alert-events；@PostConstruct 订阅（消费侧）
 *   · TimeSeriesStore(CH●)   ← 狩猎指标/网络趋势时序点
 *   · GraphStore(图○)        ← 关联图与行为图关系
 * JPA+H2(PostgreSQL) 承载 xdr_data 实体表（item/blob 两类）。
 */
@Component
@Order(0)
public class XdrDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(XdrDataSeeder.class);
    private static final String TENANT = "t-default";

    private final XdrDataRepository repo;
    private final ObjectMapper mapper;
    private final AlertStore alertStore;
    private final EventBus eventBus;
    private final TimeSeriesStore timeSeriesStore;
    private final GraphStore graphStore;

    public XdrDataSeeder(XdrDataRepository repo, ObjectMapper mapper, AlertStore alertStore,
                          EventBus eventBus, TimeSeriesStore timeSeriesStore, GraphStore graphStore) {
        this.repo = repo;
        this.mapper = mapper;
        this.alertStore = alertStore;
        this.eventBus = eventBus;
        this.timeSeriesStore = timeSeriesStore;
        this.graphStore = graphStore;
    }

    /** 注册 alert-events 订阅器（design §3.13 Kafka 消费侧）。 */
    @PostConstruct
    void subscribeAlertEvents() {
        eventBus.subscribe(Topics.ALERT_EVENTS, msg -> log.info("XDR 消费 alert-events: tenant={}, key={}",
                msg.tenantId(), msg.key()));
    }

    @Override
    public void run(org.springframework.boot.ApplicationArguments args) {
        if (repo.count() > 0) {
            return; // 幂等
        }
        try {
            persist("realtime", realtime());
            persist("queue", queue());
            persist("correlation", correlation());
            persist("rule", rules());
            persist("hunt_task", huntTasks());
            persist("hunt_rec", huntRecs());
            persist("saved_query", savedQueries());
            persist("query_example", queryExamples());
            persist("shared_query", sharedQueries());
            persist("mitre", mitre());
            persist("endpoint_asset", endpointAssets());
            persist("network_session", networkSessions());
            persist("ids_alert", idsAlerts());
            persistBlob("host_detail", "hd-1", hostDetail());
            persistBlob("process_memory", "pm-1", processMemory());
            persistBlob("behavior", "bh-1", behavior());
            persistBlob("sandbox", "sb-1", sandbox());
            persistBlob("cloud_container", "clb-1", cloudContainer());
            persistBlob("cloud_discovery", "cd-1", cloudDiscovery());
            persistBlob("cloud_serverless", "cs-1", cloudServerless());

            seedAlertStoreAndBus();   // AlertStore(ES) + EventBus(Kafka)
            seedTimeSeriesStore();    // ClickHouse 趋势
            seedGraphStore();         // 图关联
            log.info("XDR 种子数据装载完成，共 {} 行", repo.count());
        } catch (Exception e) {
            throw new IllegalStateException("XDR 种子装载失败", e);
        }
    }

    // ── 持久化辅助 ──────────────────────────────────────────────
    private void persist(String kind, List<Map<String, Object>> rows) throws Exception {
        int seq = 1;
        for (Map<String, Object> row : rows) {
            String id = (String) row.get("id");
            repo.save(new XdrDataEntity(id, TENANT, kind, seq++, mapper.writeValueAsString(row)));
        }
    }

    private void persistBlob(String kind, String id, Map<String, Object> blob) throws Exception {
        repo.save(new XdrDataEntity(id, TENANT, kind, 1, mapper.writeValueAsString(blob)));
    }

    // ── 中间件装载 ──────────────────────────────────────────────
    private void seedAlertStoreAndBus() {
        for (Map<String, Object> a : realtime()) {
            String id = (String) a.get("id");
            AlertSeverity sev = AlertSeverity.fromCode((String) a.get("severity"));
            AlertStatus st = mapStatus((String) a.get("status"));
            Alert alert = new Alert(id, TENANT, "xdr-rule-" + id, sev, riskScore(sev),
                    List.of(id), st, (String) a.get("source"));
            alertStore.persist(alert);
            eventBus.publish(Topics.ALERT_EVENTS, TENANT, id, a);
        }
    }

    private void seedTimeSeriesStore() {
        Instant now = Instant.now();
        // 狩猎指标时序点（ClickHouse）
        timeSeriesStore.write(TENANT, "hunt_weekly_hits", m("hits", 28, "week", "current"), now);
        timeSeriesStore.write(TENANT, "hunt_monthly_runs", m("runs", 120, "month", "current"), now);
        timeSeriesStore.write(TENANT, "hunt_converted_events", m("events", 7, "month", "current"), now);
        // 网络流量趋势
        timeSeriesStore.write(TENANT, "network_throughput", m("kbps", 120, "window", "1h"), now);
        timeSeriesStore.write(TENANT, "network_blocked", m("count", 8, "window", "1h"), now);

        // XDR 告警趋势时序点（ClickHouse 趋势聚合数据源）：
        // 为每条 realtime 告警按其 severity 与递减时间戳写入 xdr_alert_trend 序列，
        // 供 XdrFrontendService.realtime() 的 hourlyTrend / severityTrend 聚合。
        List<Map<String, Object>> alerts = realtime();
        for (int i = 0; i < alerts.size(); i++) {
            Map<String, Object> a = alerts.get(i);
            Instant ts = now.minusSeconds((long) i * 3600); // 每条间隔 1 小时，铺满近 12h
            timeSeriesStore.write(TENANT, "xdr_alert_trend",
                    m("severity", a.get("severity"), "source", a.get("source"), "alertId", a.get("id")), ts);
        }
    }

    private void seedGraphStore() {
        Instant now = Instant.now();
        // 关联图：host → alert → user → ip
        graphStore.addRelationship(new Relationship("n-host-1", "n-alert-1", TENANT, RelType.ACCESS, 0.92, now));
        graphStore.addRelationship(new Relationship("n-user-1", "n-host-1", TENANT, RelType.ACCESS, 0.85, now));
        graphStore.addRelationship(new Relationship("n-ip-1", "n-host-1", TENANT, RelType.COMMUNICATE, 0.78, now));
        graphStore.addRelationship(new Relationship("n-host-2", "n-alert-2", TENANT, RelType.COMMUNICATE, 0.95, now));
        graphStore.addRelationship(new Relationship("n-user-3", "n-alert-3", TENANT, RelType.ACCESS, 0.80, now));
        // 行为图：process → process / process → network
        graphStore.addRelationship(new Relationship("bh-n1", "bh-n2", TENANT, RelType.ACCESS, 0.9, now));
        graphStore.addRelationship(new Relationship("bh-n1", "bh-n3", TENANT, RelType.COMMUNICATE, 0.7, now));
    }

    private AlertStatus mapStatus(String s) {
        return switch (s == null ? "new" : s) {
            case "confirmed", "processing", "investigating" -> AlertStatus.INVESTIGATING;
            case "closed" -> AlertStatus.CLOSED;
            default -> AlertStatus.NEW;
        };
    }

    private double riskScore(AlertSeverity sev) {
        return switch (sev) {
            case CRITICAL -> 90;
            case HIGH -> 75;
            case MEDIUM -> 50;
            case LOW -> 25;
        };
    }

    // ── 种子数据（Map 字面量，形状对齐 xdr-alert-center.ts） ────
    @SuppressWarnings("unchecked")
    private static LinkedHashMap<String, Object> m(Object... kv) {
        var map = new LinkedHashMap<String, Object>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    private List<Map<String, Object>> realtime() {
        return List.of(
                m("id", "rt-1", "title", "可疑 PowerShell 编码执行", "summary", "主机 win-srv-01 检测到 -EncodedCommand 调用",
                        "severity", "critical", "source", "endpoint", "status", "new", "time", "2026-07-12 10:23:00",
                        "host", "win-srv-01", "ip", "10.0.1.12", "process", "powershell.exe", "engine", "行为引擎",
                        "autoAction", "已隔离主机", "actions", List.of("处置", "加白", "关联")),
                m("id", "rt-2", "title", "外联可疑域名 c2.evil.net", "summary", "db-node-3 频繁解析已知 C2 域名",
                        "severity", "high", "source", "network", "status", "new", "time", "2026-07-12 10:21:00",
                        "host", "db-node-3", "ip", "10.0.2.33", "process", "svchost.exe", "engine", "流量引擎",
                        "autoAction", "已阻断连接", "actions", List.of("处置", "关联")),
                m("id", "rt-3", "title", "凭据转储工具调用", "summary", "win-wk-09 进程 lsass 内存被读取",
                        "severity", "critical", "source", "memory", "status", "confirmed", "time", "2026-07-12 10:18:00",
                        "host", "win-wk-09", "ip", "10.0.1.47", "process", "mimikatz.exe", "engine", "内存引擎",
                        "autoAction", "待处理", "actions", List.of("处置", "加白")),
                m("id", "rt-4", "title", "异常横向移动 RDP", "summary", "源主机跳板至多个内网主机",
                        "severity", "high", "source", "endpoint", "status", "processing", "time", "2026-07-12 10:15:00",
                        "host", "jumphost-01", "ip", "10.0.1.5", "process", "mstsc.exe", "engine", "行为引擎",
                        "autoAction", "已告警", "actions", List.of("处置", "关联")),
                m("id", "rt-5", "title", "云 API 异常调用", "summary", "AK-PROD-001 凌晨批量调用 ListBuckets",
                        "severity", "medium", "source", "cloud", "status", "new", "time", "2026-07-12 10:10:00",
                        "host", "cloud-prod", "ip", "-", "process", "api-call", "engine", "云引擎",
                        "autoAction", "已限流", "actions", List.of("处置")),
                m("id", "rt-6", "title", "邮箱钓鱼链接点击", "summary", "用户 zhangsan 点击伪装发票邮件",
                        "severity", "medium", "source", "email", "status", "new", "time", "2026-07-12 10:05:00",
                        "host", "win-wk-12", "ip", "10.0.1.51", "process", "outlook.exe", "engine", "邮件引擎",
                        "autoAction", "已隔离邮件", "actions", List.of("处置", "关联")),
                m("id", "rt-7", "title", "身份异常登录", "summary", "管理员账号异地登录",
                        "severity", "high", "source", "identity", "status", "new", "time", "2026-07-12 09:58:00",
                        "host", "idp-01", "ip", "203.0.113.7", "process", "sshd", "engine", "身份引擎",
                        "autoAction", "待处理", "actions", List.of("处置")),
                m("id", "rt-8", "title", "零信任策略违规", "summary", "未授权访问敏感数据库",
                        "severity", "low", "source", "zero_trust", "status", "new", "time", "2026-07-12 09:50:00",
                        "host", "app-srv-02", "ip", "10.0.3.18", "process", "app", "engine", "零信任引擎",
                        "autoAction", "已阻断", "actions", List.of("处置")),
                m("id", "rt-9", "title", "防火墙拒绝次数激增", "summary", "外部对 22 端口扫描",
                        "severity", "low", "source", "firewall", "status", "new", "time", "2026-07-12 09:42:00",
                        "host", "fw-edge-01", "ip", "198.51.100.22", "process", "firewall", "engine", "防火墙引擎",
                        "autoAction", "已丢弃", "actions", List.of("处置")),
                m("id", "rt-10", "title", "SIEM 关联事件", "summary", "多源告警聚合为复合事件",
                        "severity", "medium", "source", "siem", "status", "processing", "time", "2026-07-12 09:35:00",
                        "host", "siem-01", "ip", "10.0.9.1", "process", "siem", "engine", "SIEM引擎",
                        "autoAction", "待处理", "actions", List.of("处置", "关联")),
                m("id", "rt-11", "title", "行为基线漂移", "summary", "用户 lisi 凌晨批量下载客户数据",
                        "severity", "medium", "source", "behavior", "status", "new", "time", "2026-07-12 09:30:00",
                        "host", "win-wk-21", "ip", "10.0.1.66", "process", "chrome.exe", "engine", "UEBA引擎",
                        "autoAction", "待处理", "actions", List.of("处置", "关联")),
                m("id", "rt-12", "title", "可疑网络外联", "summary", "app-srv-05 长连接未知 IP",
                        "severity", "high", "source", "network", "status", "new", "time", "2026-07-12 09:20:00",
                        "host", "app-srv-05", "ip", "10.0.3.25", "process", "nginx", "engine", "流量引擎",
                        "autoAction", "已告警", "actions", List.of("处置", "关联")));
    }

    private List<Map<String, Object>> queue() {
        return List.of(
                m("id", "q-1", "alertId", "rt-1", "title", "可疑 PowerShell 编码执行", "host", "win-srv-01",
                        "ip", "10.0.1.12", "process", "powershell.exe", "user", "admin01", "severity", "critical",
                        "source", "endpoint", "status", "investigating", "queue", "mine", "riskScore", 88,
                        "sla", "warning", "domain", "Endpoint", "detectionId", "det-1001", "incidentId", "inc-201",
                        "mitre", "T1059", "tactic", "Execution", "technique", "PowerShell",
                        "tags", List.of("横向", "凭证"), "evidenceSummary", List.of("命令行含 Base64", "父进程 winword.exe"),
                        "similarHistory", List.of("rt-3 类似凭据操作"),
                        "auditTrail", List.of(m("action", "创建", "actor", "系统", "time", "2026-07-12 10:23:00"),
                                m("action", "认领", "actor", "analyst01", "time", "2026-07-12 10:25:00")),
                        "automation", m("action", "自动隔离主机", "eligible", true, "playbook", "PB-隔离与取证",
                                "reason", "高危告警可自动处置", "status", "pending"),
                        "aiTriage", m("conclusion", "确认为攻击行为", "confidence", 92,
                                "confidenceSources", List.of("行为引擎", "威胁情报"), "falsePositiveReason", "",
                                "modelReasoning", "命令行特征匹配 T1059", "reason", "编码执行+父进程异常",
                                "recommendation", "隔离主机并取证", "requiresHuman", true, "summary", "PowerShell 编码执行疑似载荷投递"),
                        "scoreBreakdown", List.of(m("label", "严重度", "value", 30, "weight", 0.3),
                                m("label", "资产价值", "value", 25, "weight", 0.25)),
                        "triageEvidence", List.of(m("confidence", 90, "detail", "-EncodedCommand 参数",
                                "source", "EDR", "title", "命令行特征", "weight", 0.4)),
                        "assignee", "analyst01", "asset", "win-srv-01"),
                m("id", "q-2", "alertId", "rt-2", "title", "外联可疑域名 c2.evil.net", "host", "db-node-3",
                        "ip", "10.0.2.33", "process", "svchost.exe", "user", "svc-db", "severity", "high",
                        "source", "network", "status", "new", "queue", "all", "riskScore", 76, "sla", "normal",
                        "domain", "Network", "detectionId", "det-1002", "incidentId", "inc-202", "mitre", "T1071",
                        "tactic", "C2", "technique", "标准应用层协议", "tags", List.of("C2"),
                        "evidenceSummary", List.of("域名命中威胁情报"), "similarHistory", List.of(),
                        "auditTrail", List.of(m("action", "创建", "actor", "系统", "time", "2026-07-12 10:21:00")),
                        "automation", m("action", "阻断连接", "eligible", true, "playbook", "PB-阻断C2",
                                "reason", "命中情报可自动阻断", "status", "executed"),
                        "aiTriage", m("conclusion", "确认为 C2 通信", "confidence", 95,
                                "confidenceSources", List.of("威胁情报"), "falsePositiveReason", "",
                                "modelReasoning", "域名匹配 C2 IOC", "reason", "已知 C2 域名",
                                "recommendation", "阻断并溯源", "requiresHuman", false, "summary", "外联已知 C2 基础设施"),
                        "scoreBreakdown", List.of(m("label", "严重度", "value", 24, "weight", 0.3)),
                        "triageEvidence", List.of(m("confidence", 95, "detail", "域名命中情报库",
                                "source", "TI", "title", "威胁情报", "weight", 0.5)),
                        "assignee", "", "asset", "db-node-3"),
                m("id", "q-3", "alertId", "rt-5", "title", "云 API 异常调用", "host", "cloud-prod", "ip", "-",
                        "process", "api-call", "user", "AK-PROD-001", "severity", "medium", "source", "cloud",
                        "status", "new", "queue", "team", "riskScore", 52, "sla", "normal", "domain", "Cloud",
                        "detectionId", "det-1005", "incidentId", "", "mitre", "T1530", "tactic", "Collection",
                        "technique", "云数据读取", "tags", List.of("云"), "evidenceSummary", List.of("凌晨批量调用"),
                        "similarHistory", List.of(),
                        "auditTrail", List.of(m("action", "创建", "actor", "系统", "time", "2026-07-12 10:10:00")),
                        "automation", m("action", "限流", "eligible", true, "playbook", "PB-云限流",
                                "reason", "调用频率越界", "status", "executed"),
                        "aiTriage", m("conclusion", "待人工复核", "confidence", 68,
                                "confidenceSources", List.of("行为基线"), "falsePositiveReason", "",
                                "modelReasoning", "调用频率偏离基线", "reason", "异常时间批量调用",
                                "recommendation", "复核 AK 是否泄露", "requiresHuman", true, "summary", "AK 异常调用疑似泄露"),
                        "scoreBreakdown", List.of(m("label", "严重度", "value", 15, "weight", 0.3)),
                        "triageEvidence", List.of(m("confidence", 68, "detail", "频率超基线3倍",
                                "source", "CSPM", "title", "调用频率", "weight", 0.4)),
                        "assignee", "team-cloud", "asset", "cloud-prod"),
                m("id", "q-4", "alertId", "rt-7", "title", "身份异常登录", "host", "idp-01", "ip", "203.0.113.7",
                        "process", "sshd", "user", "admin-root", "severity", "high", "source", "identity",
                        "status", "investigating", "queue", "mine", "riskScore", 70, "sla", "breached",
                        "domain", "Identity", "detectionId", "det-1007", "incidentId", "inc-203", "mitre", "T1078",
                        "tactic", "Initial Access", "technique", "有效账户", "tags", List.of("身份"),
                        "evidenceSummary", List.of("异地登录"), "similarHistory", List.of(),
                        "auditTrail", List.of(m("action", "创建", "actor", "系统", "time", "2026-07-12 09:58:00"),
                                m("action", "认领", "actor", "analyst01", "time", "2026-07-12 10:00:00")),
                        "automation", m("action", "待处理", "eligible", false, "playbook", "",
                                "reason", "需人工判断是否本人", "status", "manual_required"),
                        "aiTriage", m("conclusion", "疑似账号被盗用", "confidence", 80,
                                "confidenceSources", List.of("地理情报"), "falsePositiveReason", "",
                                "modelReasoning", "登录地与常用地差异大", "reason", "异地+非常用UA",
                                "recommendation", "二次验证并冻结", "requiresHuman", true, "summary", "管理员账号异地登录"),
                        "scoreBreakdown", List.of(m("label", "严重度", "value", 21, "weight", 0.3)),
                        "triageEvidence", List.of(m("confidence", 80, "detail", "登录地罕见",
                                "source", "身份", "title", "地理异常", "weight", 0.4)),
                        "assignee", "analyst01", "asset", "idp-01"),
                m("id", "q-5", "alertId", "rt-11", "title", "行为基线漂移", "host", "win-wk-21", "ip", "10.0.1.66",
                        "process", "chrome.exe", "user", "lisi", "severity", "medium", "source", "behavior",
                        "status", "false_positive", "queue", "all", "riskScore", 40, "sla", "normal",
                        "domain", "UEBA", "detectionId", "det-1011", "incidentId", "", "mitre", "T1530",
                        "tactic", "Collection", "technique", "数据暂存", "tags", List.of("UEBA"),
                        "evidenceSummary", List.of("下载量超基线"), "similarHistory", List.of(),
                        "auditTrail", List.of(m("action", "创建", "actor", "系统", "time", "2026-07-12 09:30:00"),
                                m("action", "标记误报", "actor", "analyst02", "time", "2026-07-12 09:40:00")),
                        "automation", m("action", "自动关闭", "eligible", true, "playbook", "",
                                "reason", "确认为正常业务", "status", "auto_closed"),
                        "aiTriage", m("conclusion", "误报", "confidence", 75,
                                "confidenceSources", List.of("业务日历"), "falsePositiveReason", "月末例行报表下载",
                                "modelReasoning", "下载行为符合月末规律", "reason", "月末固定业务",
                                "recommendation", "加白并通知用户", "requiresHuman", false, "summary", "月末报表下载"),
                        "scoreBreakdown", List.of(m("label", "严重度", "value", 12, "weight", 0.3)),
                        "triageEvidence", List.of(m("confidence", 75, "detail", "月末时间窗口",
                                "source", "日历", "title", "业务规律", "weight", 0.3)),
                        "assignee", "", "asset", "win-wk-21"),
                m("id", "q-6", "alertId", "rt-4", "title", "异常横向移动 RDP", "host", "jumphost-01",
                        "ip", "10.0.1.5", "process", "mstsc.exe", "user", "ops-user", "severity", "high",
                        "source", "endpoint", "status", "closed", "queue", "team", "riskScore", 72, "sla", "normal",
                        "domain", "Endpoint", "detectionId", "det-1004", "incidentId", "inc-201", "mitre", "T1021",
                        "tactic", "Lateral Movement", "technique", "远程服务", "tags", List.of("横向"),
                        "evidenceSummary", List.of("多主机 RDP"), "similarHistory", List.of(),
                        "auditTrail", List.of(m("action", "创建", "actor", "系统", "time", "2026-07-12 10:15:00"),
                                m("action", "关闭", "actor", "analyst02", "time", "2026-07-12 10:30:00")),
                        "automation", m("action", "待处理", "eligible", false, "playbook", "",
                                "reason", "运维窗口确认", "status", "not_eligible"),
                        "aiTriage", m("conclusion", "已关闭", "confidence", 90,
                                "confidenceSources", List.of("运维窗口"), "falsePositiveReason", "运维窗口内操作",
                                "modelReasoning", "时间窗口匹配运维", "reason", "运维期内",
                                "recommendation", "无需处置", "requiresHuman", false, "summary", "运维期横向移动"),
                        "scoreBreakdown", List.of(m("label", "严重度", "value", 22, "weight", 0.3)),
                        "triageEvidence", List.of(m("confidence", 90, "detail", "运维窗口内",
                                "source", "CMDB", "title", "运维时间", "weight", 0.3)),
                        "assignee", "team-endpoint", "asset", "jumphost-01"));
    }

    private List<Map<String, Object>> correlation() {
        return List.of(
                m("id", "cc-1", "incidentId", "inc-201", "title", "凭据窃取横向扩散事件", "status", "open",
                        "riskScore", 90, "hosts", List.of("win-srv-01", "jumphost-01", "win-wk-09"),
                        "users", List.of("admin01", "ops-user"), "alertIds", List.of("rt-1", "rt-3", "rt-4"),
                        "tags", List.of("横向", "凭据", "C2"),
                        "aiNarrative", "攻击者通过钓鱼邮件投递载荷,利用 PowerShell 执行编码命令,进而读取凭据并横向移动至多台主机。",
                        "recommendations", List.of("立即隔离 win-srv-01", "重置 admin01 凭据", "全网排查 mimikatz 痕迹"),
                        "signals", List.of(m("detail", "PowerShell 编码执行", "module", "Endpoint", "time", "2026-07-12 10:23:00", "type", "process"),
                                m("detail", "lsass 内存读取", "module", "Endpoint", "time", "2026-07-12 10:18:00", "type", "memory")),
                        "causalityTimeline", List.of(
                                m("detail", "钓鱼邮件投递", "module", "Email", "outcome", "载荷落地", "time", "2026-07-12 09:00:00", "title", "初始访问"),
                                m("detail", "PowerShell 编码执行", "module", "Endpoint", "outcome", "载荷执行", "time", "2026-07-12 10:23:00", "title", "执行"),
                                m("detail", "凭据转储", "module", "Endpoint", "outcome", "凭据泄露", "time", "2026-07-12 10:18:00", "title", "凭据访问"),
                                m("detail", "SOAR 自动隔离", "module", "SOAR", "outcome", "主机隔离", "time", "2026-07-12 10:25:00", "title", "响应")),
                        "graphNodes", List.of(
                                m("id", "n-alert-1", "label", "PowerShell 告警", "category", "alert", "risk", "critical", "value", 88),
                                m("id", "n-host-1", "label", "win-srv-01", "category", "endpoint", "risk", "critical", "value", 80),
                                m("id", "n-user-1", "label", "admin01", "category", "identity", "risk", "high", "value", 70),
                                m("id", "n-ip-1", "label", "10.0.1.12", "category", "ip", "risk", "high", "value", 60)),
                        "graphEdges", List.of(
                                m("confidence", 92, "reason", "进程来源", "source", "n-host-1", "target", "n-alert-1"),
                                m("confidence", 85, "reason", "账号关联", "source", "n-user-1", "target", "n-host-1"),
                                m("confidence", 78, "reason", "IP 关联", "source", "n-ip-1", "target", "n-host-1")),
                        "groupingReasons", List.of(
                                m("confidence", 90, "detail", "同一攻击链", "title", "攻击链关联", "type", "time_window"),
                                m("confidence", 85, "detail", "同一主机", "title", "主机关联", "type", "entity")),
                        "playbooks", List.of(
                                m("name", "PB-隔离与取证", "owner", "soc", "status", "executed"),
                                m("name", "PB-凭据重置", "owner", "iam", "status", "waiting_approval"))),
                m("id", "cc-2", "incidentId", "inc-202", "title", "C2 外联事件", "status", "contained",
                        "riskScore", 76, "hosts", List.of("db-node-3"), "users", List.of("svc-db"),
                        "alertIds", List.of("rt-2", "rt-12"), "tags", List.of("C2", "网络"),
                        "aiNarrative", "数据库主机外联已知 C2 基础设施,经情报匹配后阻断。",
                        "recommendations", List.of("阻断 c2.evil.net", "审查 db-node-3 横向痕迹"),
                        "signals", List.of(m("detail", "外联 c2.evil.net", "module", "Network", "time", "2026-07-12 10:21:00", "type", "dns")),
                        "causalityTimeline", List.of(
                                m("detail", "DNS 解析 C2", "module", "Network", "outcome", "命中情报", "time", "2026-07-12 10:21:00", "title", "C2 通信"),
                                m("detail", "自动阻断", "module", "SOAR", "outcome", "连接阻断", "time", "2026-07-12 10:22:00", "title", "响应")),
                        "graphNodes", List.of(
                                m("id", "n-alert-2", "label", "C2 告警", "category", "alert", "risk", "high", "value", 76),
                                m("id", "n-host-2", "label", "db-node-3", "category", "endpoint", "risk", "high", "value", 70)),
                        "graphEdges", List.of(m("confidence", 95, "reason", "外联来源", "source", "n-host-2", "target", "n-alert-2")),
                        "groupingReasons", List.of(m("confidence", 95, "detail", "同一 C2 域名", "title", "情报关联", "type", "rule")),
                        "playbooks", List.of(m("name", "PB-阻断C2", "owner", "soc", "status", "executed"))),
                m("id", "cc-3", "incidentId", "inc-203", "title", "身份盗用事件", "status", "watching",
                        "riskScore", 70, "hosts", List.of("idp-01"), "users", List.of("admin-root"),
                        "alertIds", List.of("rt-7"), "tags", List.of("身份"),
                        "aiNarrative", "管理员账号异地登录,疑似被盗用,已触发二次验证观察。",
                        "recommendations", List.of("强制 MFA", "审查 admin-root 近期操作"),
                        "signals", List.of(m("detail", "异地登录", "module", "Identity", "time", "2026-07-12 09:58:00", "type", "login")),
                        "causalityTimeline", List.of(
                                m("detail", "异地登录", "module", "Identity", "outcome", "待验证", "time", "2026-07-12 09:58:00", "title", "异常登录"),
                                m("detail", "AI 研判", "module", "AI", "outcome", "疑似盗用", "time", "2026-07-12 10:00:00", "title", "研判")),
                        "graphNodes", List.of(
                                m("id", "n-alert-3", "label", "登录告警", "category", "alert", "risk", "high", "value", 70),
                                m("id", "n-user-3", "label", "admin-root", "category", "identity", "risk", "high", "value", 65)),
                        "graphEdges", List.of(m("confidence", 80, "reason", "账号关联", "source", "n-user-3", "target", "n-alert-3")),
                        "groupingReasons", List.of(m("confidence", 80, "detail", "同一账号", "title", "实体关联", "type", "entity")),
                        "playbooks", List.of(m("name", "PB-强制MFA", "owner", "iam", "status", "available"))),
                m("id", "cc-4", "incidentId", "inc-204", "title", "云凭据泄露事件", "status", "open",
                        "riskScore", 65, "hosts", List.of("cloud-prod"), "users", List.of("AK-PROD-001"),
                        "alertIds", List.of("rt-5"), "tags", List.of("云"),
                        "aiNarrative", "云 AK 异常调用,疑似凭据泄露,已自动限流并观察。",
                        "recommendations", List.of("轮换 AK-PROD-001", "审查云审计日志"),
                        "signals", List.of(m("detail", "批量 ListBuckets", "module", "Cloud", "time", "2026-07-12 10:10:00", "type", "api")),
                        "causalityTimeline", List.of(m("detail", "批量调用", "module", "Cloud", "outcome", "限流", "time", "2026-07-12 10:10:00", "title", "异常调用")),
                        "graphNodes", List.of(m("id", "n-alert-4", "label", "云告警", "category", "cloud", "risk", "medium", "value", 52)),
                        "graphEdges", List.of(),
                        "groupingReasons", List.of(m("confidence", 68, "detail", "AK 关联", "title", "AI 推断", "type", "ai_inference")),
                        "playbooks", List.of(m("name", "PB-云限流", "owner", "cloud", "status", "executed"))));
    }

    private List<Map<String, Object>> rules() {
        return List.of(
                m("id", "ar-1", "name", "PowerShell 编码执行检测", "description", "检测 -EncodedCommand 参数调用",
                        "category", "built_in", "severity", "critical", "source", "endpoint", "enabled", true,
                        "logic", List.of("进程名=powershell.exe", "命令行含 -EncodedCommand"),
                        "responses", List.of("隔离主机", "告警"), "defaultAction", "隔离", "hits7d", 12, "version", "v1.3", "updatedAt", "2026-07-10"),
                m("id", "ar-2", "name", "C2 域名外联检测", "description", "命中威胁情报的 C2 域名外联",
                        "category", "built_in", "severity", "high", "source", "network", "enabled", true,
                        "logic", List.of("DNS 域名命中 TI"), "responses", List.of("阻断连接"),
                        "defaultAction", "阻断", "hits7d", 8, "version", "v2.0", "updatedAt", "2026-07-09"),
                m("id", "ar-3", "name", "凭据转储检测", "description", "lsass 内存读取行为",
                        "category", "mitre", "severity", "critical", "source", "memory", "enabled", true,
                        "logic", List.of("目标进程=lsass.exe", "访问掩码含 VM_READ"),
                        "responses", List.of("告警", "隔离"), "defaultAction", "告警", "hits7d", 3, "version", "v1.1", "updatedAt", "2026-07-08"),
                m("id", "ar-4", "name", "云 AK 异常调用", "description", "云 AK 调用频率超基线",
                        "category", "custom", "severity", "medium", "source", "cloud", "enabled", true,
                        "logic", List.of("调用频率>基线3倍"), "responses", List.of("限流"),
                        "defaultAction", "限流", "hits7d", 5, "version", "v0.9", "updatedAt", "2026-07-11"),
                m("id", "ar-5", "name", "身份异地登录检测", "description", "管理员异地登录",
                        "category", "built_in", "severity", "high", "source", "identity", "enabled", true,
                        "logic", List.of("登录地!=常用地"), "responses", List.of("二次验证"),
                        "defaultAction", "二次验证", "hits7d", 6, "version", "v1.2", "updatedAt", "2026-07-07"),
                m("id", "ar-6", "name", "旧版横向移动规则(停用)", "description", "已停用的旧版 RDP 横向规则",
                        "category", "disabled", "severity", "medium", "source", "endpoint", "enabled", false,
                        "logic", List.of("RDP 多跳"), "responses", List.of("告警"),
                        "defaultAction", "告警", "hits7d", 0, "version", "v0.5", "updatedAt", "2026-06-30"),
                m("id", "ar-7", "name", "UEBA 数据下载基线漂移", "description", "下载量超基线",
                        "category", "custom", "severity", "medium", "source", "behavior", "enabled", true,
                        "logic", List.of("下载量>基线2倍"), "responses", List.of("告警"),
                        "defaultAction", "告警", "hits7d", 9, "version", "v1.0", "updatedAt", "2026-07-05"));
    }

    private List<Map<String, Object>> huntTasks() {
        return List.of(
                m("id", "ht-1", "name", "全网 mimikatz 痕迹排查", "creator", "analyst01", "status", "active", "priority", "high", "hits", 4, "lastRun", "2026-07-12 08:00:00"),
                m("id", "ht-2", "name", "C2 域名被动 DNS 排查", "creator", "analyst02", "status", "active", "priority", "medium", "hits", 2, "lastRun", "2026-07-11 22:00:00"),
                m("id", "ht-3", "name", "云 AK 异常使用排查", "creator", "team-cloud", "status", "active", "priority", "medium", "hits", 1, "lastRun", "2026-07-11 10:00:00"),
                m("id", "ht-4", "name", "横向移动 RDP 链排查", "creator", "analyst01", "status", "paused", "priority", "low", "hits", 0, "lastRun", "2026-07-09 18:00:00"),
                m("id", "ht-5", "name", "身份异常登录回溯", "creator", "team-iam", "status", "active", "priority", "medium", "hits", 3, "lastRun", "2026-07-12 06:00:00"));
    }

    private List<Map<String, Object>> huntRecs() {
        return List.of(
                m("id", "hr-1", "title", "关注 T1059 PowerShell 执行", "recommendation", "排查所有 -EncodedCommand 调用并关联父进程", "source", "社区威胁情报", "confidence", "high", "publishedAt", "2026-07-10"),
                m("id", "hr-2", "title", "关注 T1071 C2 协议", "recommendation", "审查标准协议外联流量并匹配情报", "source", "MITRE ATT&CK", "confidence", "medium", "publishedAt", "2026-07-08"),
                m("id", "hr-3", "title", "关注云 AK 泄露模式", "recommendation", "排查凌晨批量 API 调用并轮换 AK", "source", "云安全社区", "confidence", "medium", "publishedAt", "2026-07-06"),
                m("id", "hr-4", "title", "关注 T1078 有效账户滥用", "recommendation", "回溯管理员异地登录与权限变更", "source", "身份安全社区", "confidence", "low", "publishedAt", "2026-07-04"));
    }

    private List<Map<String, Object>> savedQueries() {
        return List.of(
                m("id", "sq-1", "name", "mimikatz 进程排查", "description", "查找 mimikatz 相关进程", "language", "eql",
                        "query", "process where name=\"mimikatz.exe\"", "owner", "analyst01", "visibility", "private",
                        "hits", 4, "lastRun", "2026-07-12 08:00:00", "duration", "12s", "schedule", "手动", "mitre", List.of("T1003"), "tags", List.of("凭据")),
                m("id", "sq-2", "name", "C2 域名 DNS 查询", "description", "被动 DNS 查询 C2 域名", "language", "kql",
                        "query", "dns where query_name=\"c2.evil.net\"", "owner", "analyst02", "visibility", "team",
                        "hits", 2, "lastRun", "2026-07-11 22:00:00", "duration", "30s", "schedule", "每日", "mitre", List.of("T1071"), "tags", List.of("C2", "网络")),
                m("id", "sq-3", "name", "PowerShell 编码执行", "description", "EQL 检测编码命令", "language", "eql",
                        "query", "process where command_line like \"-EncodedCommand\"", "owner", "analyst01", "visibility", "team",
                        "hits", 12, "lastRun", "2026-07-12 10:00:00", "duration", "8s", "schedule", "每小时", "mitre", List.of("T1059"), "tags", List.of("执行")),
                m("id", "sq-4", "name", "YARA 内存扫描规则", "description", "可疑内存区域 YARA 命中", "language", "yara",
                        "query", "rule mimikatz_sig { strings: $a=\"mimikatz\" }", "owner", "analyst02", "visibility", "private",
                        "hits", 1, "lastRun", "2026-07-10 14:00:00", "duration", "45s", "schedule", "手动", "mitre", List.of("T1003"), "tags", List.of("内存")),
                m("id", "sq-5", "name", "云 AK 调用 SQL", "description", "SQL 查询云审计 AK 调用", "language", "sql",
                        "query", "select * from cloud_audit where ak='AK-PROD-001'", "owner", "team-cloud", "visibility", "team",
                        "hits", 5, "lastRun", "2026-07-12 02:00:00", "duration", "3s", "schedule", "每日", "mitre", List.of("T1530"), "tags", List.of("云")),
                m("id", "sq-6", "name", "Sigma 身份异常登录", "description", "Sigma 规则匹配异地登录", "language", "sigma",
                        "query", "log_source=\"identity\" event=\"login\" geo=\"rare\"", "owner", "team-iam", "visibility", "team",
                        "hits", 6, "lastRun", "2026-07-12 06:00:00", "duration", "5s", "schedule", "每小时", "mitre", List.of("T1078"), "tags", List.of("身份")));
    }

    private List<Map<String, Object>> queryExamples() {
        return List.of(
                m("id", "ex-1", "name", "EQL 示例:编码命令", "language", "eql", "mitre", List.of("T1059"),
                        "query", "process where command_line like \"-EncodedCommand\"", "summary", "检测 PowerShell 编码执行"),
                m("id", "ex-2", "name", "KQL 示例:C2 域名", "language", "kql", "mitre", List.of("T1071"),
                        "query", "dns where query_name contains \"evil\"", "summary", "被动 DNS C2 排查"));
    }

    private List<Map<String, Object>> sharedQueries() {
        return List.of(
                m("id", "sh-1", "name", "通用 mimikatz 排查", "summary", "社区维护的 mimikatz 进程排查规则", "language", "eql",
                        "maintainer", "SOC 社区", "source", "社区", "adoptionCount", 120, "updatedAt", "2026-07-09", "mitre", List.of("T1003"), "tags", List.of("凭据", "内存")),
                m("id", "sh-2", "name", "通用 C2 DNS 规则", "summary", "C2 域名被动 DNS 查询", "language", "kql",
                        "maintainer", "威胁情报社区", "source", "社区", "adoptionCount", 88, "updatedAt", "2026-07-07", "mitre", List.of("T1071"), "tags", List.of("C2", "网络")),
                m("id", "sh-3", "name", "云 AK 异常 SQL", "summary", "云审计 AK 异常调用 SQL", "language", "sql",
                        "maintainer", "云安全社区", "source", "社区", "adoptionCount", 45, "updatedAt", "2026-07-05", "mitre", List.of("T1530"), "tags", List.of("云")),
                m("id", "sh-4", "name", "身份 Sigma 规则", "summary", "异地登录 Sigma 规则", "language", "sigma",
                        "maintainer", "身份社区", "source", "社区", "adoptionCount", 67, "updatedAt", "2026-07-03", "mitre", List.of("T1078"), "tags", List.of("身份")),
                m("id", "sh-5", "name", "YARA 内存规则", "summary", "通用可疑内存 YARA", "language", "yara",
                        "maintainer", "内存安全社区", "source", "社区", "adoptionCount", 33, "updatedAt", "2026-07-01", "mitre", List.of("T1003"), "tags", List.of("内存")));
    }

    private List<Map<String, Object>> mitre() {
        return List.of(
                m("id", "T1059", "name", "命令解释器", "tactic", "Execution", "coverage", "strong", "linkedQueries", 2),
                m("id", "T1071", "name", "标准应用层协议", "tactic", "C2", "coverage", "strong", "linkedQueries", 1),
                m("id", "T1003", "name", "操作系统凭据转储", "tactic", "Credential Access", "coverage", "partial", "linkedQueries", 2),
                m("id", "T1078", "name", "有效账户", "tactic", "Initial Access", "coverage", "partial", "linkedQueries", 1),
                m("id", "T1021", "name", "远程服务", "tactic", "Lateral Movement", "coverage", "gap", "linkedQueries", 0),
                m("id", "T1530", "name", "云数据读取", "tactic", "Collection", "coverage", "partial", "linkedQueries", 1),
                m("id", "T1486", "name", "数据加密勒索", "tactic", "Impact", "coverage", "gap", "linkedQueries", 0),
                m("id", "T1566", "name", "钓鱼链接", "tactic", "Initial Access", "coverage", "strong", "linkedQueries", 0),
                m("id", "T1055", "name", "进程注入", "tactic", "Defense Evasion", "coverage", "gap", "linkedQueries", 0),
                m("id", "T1070", "name", "痕迹清除", "tactic", "Defense Evasion", "coverage", "partial", "linkedQueries", 0));
    }

    private List<Map<String, Object>> endpointAssets() {
        return List.of(
                m("id", "ea-1", "hostId", "h-01", "hostname", "win-srv-01", "host", "win-srv-01", "ip", "10.0.1.12",
                        "os", "Windows Server 2019", "status", "online", "risk", "high", "health", 72, "cpuUsage", 68,
                        "memoryUsage", 75, "load", 2.1, "agentVersion", "3.2.1", "lastSeen", "2026-07-12 10:30:00",
                        "lastHeartbeat", "2026-07-12 10:30:00", "tags", List.of("域控", "核心"), "user", "admin01", "warning", true),
                m("id", "ea-2", "hostId", "h-02", "hostname", "db-node-3", "host", "db-node-3", "ip", "10.0.2.33",
                        "os", "CentOS 7", "status", "online", "risk", "high", "health", 65, "cpuUsage", 80,
                        "memoryUsage", 88, "load", 3.5, "agentVersion", "3.2.1", "lastSeen", "2026-07-12 10:30:00",
                        "lastHeartbeat", "2026-07-12 10:30:00", "tags", List.of("数据库"), "user", "svc-db", "warning", true),
                m("id", "ea-3", "hostId", "h-03", "hostname", "win-wk-09", "host", "win-wk-09", "ip", "10.0.1.47",
                        "os", "Windows 10", "status", "online", "risk", "medium", "health", 85, "cpuUsage", 30,
                        "memoryUsage", 55, "load", 0.8, "agentVersion", "3.1.9", "lastSeen", "2026-07-12 10:29:00",
                        "lastHeartbeat", "2026-07-12 10:29:00", "tags", List.of("办公"), "user", "user09"),
                m("id", "ea-4", "hostId", "h-04", "hostname", "jumphost-01", "host", "jumphost-01", "ip", "10.0.1.5",
                        "os", "Ubuntu 22.04", "status", "online", "risk", "medium", "health", 90, "cpuUsage", 20,
                        "memoryUsage", 40, "load", 0.3, "agentVersion", "3.2.1", "lastSeen", "2026-07-12 10:30:00",
                        "lastHeartbeat", "2026-07-12 10:30:00", "tags", List.of("跳板"), "user", "ops-user"),
                m("id", "ea-5", "hostId", "h-05", "hostname", "app-srv-02", "host", "app-srv-02", "ip", "10.0.3.18",
                        "os", "Ubuntu 22.04", "status", "online", "risk", "low", "health", 95, "cpuUsage", 15,
                        "memoryUsage", 35, "load", 0.2, "agentVersion", "3.2.1", "lastSeen", "2026-07-12 10:30:00",
                        "lastHeartbeat", "2026-07-12 10:30:00", "tags", List.of("应用"), "user", "appuser"),
                m("id", "ea-6", "hostId", "h-06", "hostname", "win-wk-21", "host", "win-wk-21", "ip", "10.0.1.66",
                        "os", "Windows 10", "status", "offline", "risk", "low", "health", 0, "cpuUsage", 0,
                        "memoryUsage", 0, "load", 0.0, "agentVersion", "3.1.9", "lastSeen", "2026-07-11 18:00:00",
                        "lastHeartbeat", "2026-07-11 18:00:00", "tags", List.of("办公"), "user", "lisi"),
                m("id", "ea-7", "hostId", "h-07", "hostname", "cloud-prod", "host", "cloud-prod", "ip", "-",
                        "os", "Linux", "status", "online", "risk", "medium", "health", 88, "cpuUsage", 45,
                        "memoryUsage", 60, "load", 1.2, "agentVersion", "3.2.1", "lastSeen", "2026-07-12 10:30:00",
                        "lastHeartbeat", "2026-07-12 10:30:00", "tags", List.of("云"), "user", "AK-PROD-001",
                        "cloudProvider", "阿里云", "region", "cn-hangzhou", "project", "prod"));
    }

    private List<Map<String, Object>> networkSessions() {
        return List.of(
                m("id", "ns-1", "source", "win-srv-01", "destination", "c2.evil.net", "sourceIp", "10.0.1.12",
                        "destinationIp", "203.0.113.99", "sourcePort", 51012, "destinationPort", 443, "protocol", "HTTPS",
                        "application", "HTTPS", "country", "美国", "bytes", "2.3MB", "bytesIn", "200KB", "bytesOut", "2.1MB",
                        "duration", "00:05:12", "throughput", "8KB/s", "packets", 1234, "port", 443, "riskScore", 85,
                        "status", "blocked", "time", "2026-07-12 10:21:00", "verdict", "alert"),
                m("id", "ns-2", "source", "db-node-3", "destination", "10.0.2.50", "sourceIp", "10.0.2.33",
                        "destinationIp", "10.0.2.50", "sourcePort", 3306, "destinationPort", 3306, "protocol", "MySQL",
                        "application", "MySQL", "country", "内网", "bytes", "5.6MB", "bytesIn", "3.2MB", "bytesOut", "2.4MB",
                        "duration", "00:10:00", "throughput", "10KB/s", "packets", 5600, "port", 3306, "riskScore", 20,
                        "status", "active", "time", "2026-07-12 10:15:00", "verdict", "normal"),
                m("id", "ns-3", "source", "app-srv-05", "destination", "198.51.100.7", "sourceIp", "10.0.3.25",
                        "destinationIp", "198.51.100.7", "sourcePort", 44000, "destinationPort", 8443, "protocol", "TCP",
                        "application", "自定义", "country", "美国", "bytes", "1.1MB", "bytesIn", "100KB", "bytesOut", "1.0MB",
                        "duration", "00:30:00", "throughput", "6KB/s", "packets", 980, "port", 8443, "riskScore", 60,
                        "status", "active", "time", "2026-07-12 09:20:00", "verdict", "suspicious"),
                m("id", "ns-4", "source", "win-wk-09", "destination", "internal-share", "sourceIp", "10.0.1.47",
                        "destinationIp", "10.0.1.10", "sourcePort", 445, "destinationPort", 445, "protocol", "SMB",
                        "application", "SMB", "country", "内网", "bytes", "3.0MB", "bytesIn", "2.8MB", "bytesOut", "200KB",
                        "duration", "00:02:00", "throughput", "25KB/s", "packets", 4300, "port", 445, "riskScore", 40,
                        "status", "active", "time", "2026-07-12 10:00:00", "verdict", "normal"),
                m("id", "ns-5", "source", "idp-01", "destination", "203.0.113.7", "sourceIp", "10.0.9.1",
                        "destinationIp", "203.0.113.7", "sourcePort", 22, "destinationPort", 22, "protocol", "SSH",
                        "application", "SSH", "country", "俄罗斯", "bytes", "500KB", "bytesIn", "450KB", "bytesOut", "50KB",
                        "duration", "00:01:30", "throughput", "5KB/s", "packets", 120, "port", 22, "riskScore", 70,
                        "status", "blocked", "time", "2026-07-12 09:58:00", "verdict", "alert"),
                m("id", "ns-6", "source", "win-wk-21", "destination", "report.dlp.local", "sourceIp", "10.0.1.66",
                        "destinationIp", "10.0.8.9", "sourcePort", 51000, "destinationPort", 443, "protocol", "HTTPS",
                        "application", "HTTPS", "country", "内网", "bytes", "8.0MB", "bytesIn", "7.5MB", "bytesOut", "500KB",
                        "duration", "00:08:00", "throughput", "16KB/s", "packets", 8800, "port", 443, "riskScore", 25,
                        "status", "active", "time", "2026-07-12 09:30:00", "verdict", "normal"),
                m("id", "ns-7", "source", "fw-edge-01", "destination", "198.51.100.22", "sourceIp", "198.51.100.22",
                        "destinationIp", "10.0.0.1", "sourcePort", 12345, "destinationPort", 22, "protocol", "TCP",
                        "application", "扫描", "country", "外网", "bytes", "120KB", "bytesIn", "100KB", "bytesOut", "20KB",
                        "duration", "00:00:30", "throughput", "4KB/s", "packets", 300, "port", 22, "riskScore", 35,
                        "status", "blocked", "time", "2026-07-12 09:42:00", "verdict", "suspicious"),
                m("id", "ns-8", "source", "win-srv-01", "destination", "10.0.1.5", "sourceIp", "10.0.1.12",
                        "destinationIp", "10.0.1.5", "sourcePort", 3389, "destinationPort", 3389, "protocol", "RDP",
                        "application", "RDP", "country", "内网", "bytes", "2.0MB", "bytesIn", "1.8MB", "bytesOut", "200KB",
                        "duration", "00:15:00", "throughput", "2KB/s", "packets", 2200, "port", 3389, "riskScore", 55,
                        "status", "active", "time", "2026-07-12 10:15:00", "verdict", "suspicious"));
    }

    private List<Map<String, Object>> idsAlerts() {
        return List.of(
                m("id", "id-1", "signatureId", "SID-2001", "signatureName", "ET MALWARE C2 Checkin", "severity", "high",
                        "classification", "A Network Trojan was Detected", "category", "木马通信", "action", "alert",
                        "protocol", "TCP", "application", "HTTPS", "source", "win-srv-01", "sourceIp", "10.0.1.12",
                        "sourcePort", 51012, "destination", "c2.evil.net", "destinationIp", "203.0.113.99", "destinationPort", 443,
                        "eventType", "trojan", "ruleset", "ET-open", "riskScore", 85, "cve", "", "mitreTechnique", "T1071", "time", "2026-07-12 10:21:00"),
                m("id", "id-2", "signatureId", "SID-2002", "signatureName", "ET SCAN Nmap扫描", "severity", "low",
                        "classification", "Attempted Information Leak", "category", "扫描", "action", "drop",
                        "protocol", "TCP", "application", "SCAN", "source", "外网", "sourceIp", "198.51.100.22",
                        "sourcePort", 12345, "destination", "fw-edge-01", "destinationIp", "10.0.0.1", "destinationPort", 22,
                        "eventType", "scan", "ruleset", "ET-open", "riskScore", 30, "cve", "", "mitreTechnique", "", "time", "2026-07-12 09:42:00"),
                m("id", "id-3", "signatureId", "SID-2003", "signatureName", "ET POLICY SSH 外部", "severity", "medium",
                        "classification", "Misc Potentially Bad Traffic", "category", "策略", "action", "alert",
                        "protocol", "TCP", "application", "SSH", "source", "idp-01", "sourceIp", "10.0.9.1",
                        "sourcePort", 22, "destination", "203.0.113.7", "destinationIp", "203.0.113.7", "destinationPort", 22,
                        "eventType", "policy", "ruleset", "ET-pro", "riskScore", 70, "cve", "", "mitreTechnique", "T1078", "time", "2026-07-12 09:58:00"),
                m("id", "id-4", "signatureId", "SID-2004", "signatureName", "ET EXPLOIT 已知漏洞利用", "severity", "critical",
                        "classification", "A Network Trojan was Detected", "category", "漏洞利用", "action", "reject",
                        "protocol", "TCP", "application", "HTTP", "source", "外网", "sourceIp", "198.51.100.55",
                        "sourcePort", 40000, "destination", "app-srv-02", "destinationIp", "10.0.3.18", "destinationPort", 80,
                        "eventType", "exploit", "ruleset", "ET-pro", "riskScore", 90, "cve", "CVE-2026-1234", "mitreTechnique", "T1190", "time", "2026-07-12 09:10:00"),
                m("id", "id-5", "signatureId", "SID-2005", "signatureName", "ET INFO 可疑 DNS 查询", "severity", "medium",
                        "classification", "Unknown Traffic", "category", "DNS", "action", "pass",
                        "protocol", "UDP", "application", "DNS", "source", "db-node-3", "sourceIp", "10.0.2.33",
                        "sourcePort", 5353, "destination", "c2.evil.net", "destinationIp", "203.0.113.99", "destinationPort", 53,
                        "eventType", "dns", "ruleset", "ET-open", "riskScore", 50, "cve", "", "mitreTechnique", "T1071", "time", "2026-07-12 10:21:30"),
                m("id", "id-6", "signatureId", "SID-2006", "signatureName", "ET SCAN 端口扫描 3389", "severity", "low",
                        "classification", "Attempted Recon", "category", "扫描", "action", "drop",
                        "protocol", "TCP", "application", "RDP", "source", "外网", "sourceIp", "198.51.100.77",
                        "sourcePort", 50000, "destination", "win-srv-01", "destinationIp", "10.0.1.12", "destinationPort", 3389,
                        "eventType", "scan", "ruleset", "ET-open", "riskScore", 25, "cve", "", "mitreTechnique", "", "time", "2026-07-12 08:30:00"));
    }

    // ── blob 类（单行完整响应） ──────────────────────────────────
    private Map<String, Object> hostDetail() {
        return m("hostId", "h-01", "host", "win-srv-01", "hostname", "win-srv-01", "ip", "10.0.1.12",
                "os", "Windows Server 2019", "status", "online", "lastReportTime", "2026-07-12 10:30:00",
                "datakitVersion", "1.2.3", "collectors", List.of("host", "process", "network", "memory"),
                "systemInfo", m("arch", "x86_64", "bootTime", "2026-07-10 08:00:00", "hostName", "win-srv-01",
                        "kernel", "10.0.17763", "os", "Windows", "platform", "Windows Server",
                        "platformFamily", "Server", "platformVersion", "2019"),
                "processor", m("cores", 8, "frequency", "2.4GHz", "modelName", "Xeon E5", "vendorId", "GenuineIntel"),
                "memory", m("swapTotal", "0B", "total", "16GB"),
                "disks", m("local", "100GB",
                        "partitions", List.of(m("fs", "C:", "mount", "C:", "name", "C:", "total", "100GB")),
                        "virtual", "8GB"),
                "networks", List.of(m("flags", List.of("up", "broadcast"), "ip4", List.of("10.0.1.12"),
                        "ip6", List.of("fe80::1"), "mac", "00:0c:29:00:00:01", "mtu", 1500, "name", "eth0")),
                "conntrack", m("assigned", 128, "dropFrag", 0, "found", 200, "insertFailed", 0, "inserted", 200,
                        "max", 65535, "needRestart", 0, "overflowDrop", 0, "tracked", 200, "untracked", 10),
                "fileHandles", m("allocated", 1024, "max", 65535),
                "cloud", m("instanceId", "i-bp1xxxx", "instanceName", "win-srv-01", "networkType", "vpc",
                        "payType", "包年包月", "platform", "阿里云", "privateIp", "10.0.1.12",
                        "region", "cn-hangzhou", "securityGroups", "sg-default", "spec", "8C16G", "zone", "cn-hangzhou-h"),
                "extendedAttributes", List.of(m("name", "业务", "type", "K", "value", "核心域控"),
                        m("name", "责任", "type", "L", "value", "安全组A")),
                "processes", List.of(m("cpu", 68.0, "mem", 75.0, "name", "powershell.exe", "pid", 1234),
                        m("cpu", 5.0, "mem", 10.0, "name", "svchost.exe", "pid", 5678)),
                "containers", 0, "events", 12, "logs", 1024,
                "logFilter", m("host", "win-srv-01", "index", "win-srv-01"),
                "metrics", m(
                        "cpu", m("active", "cpu",
                                "stats", List.of(m("avg", "45%", "max", "90%", "min", "5%", "name", "usage")),
                                "tabs", List.of(m("key", "cpu", "label", "CPU")),
                                "series", List.of(m("data", List.of(m("time", "10:00", "value", 40), m("time", "10:30", "value", 68)), "name", "usage"))),
                        "disk", m("active", "disk",
                                "stats", List.of(m("avg", "60%", "max", "80%", "min", "20%", "name", "usage")),
                                "tabs", List.of(m("key", "disk", "label", "磁盘")),
                                "series", List.of(m("data", List.of(m("time", "10:00", "value", 60)), "name", "usage"))),
                        "memory", m("active", "memory",
                                "stats", List.of(m("avg", "75%", "max", "88%", "min", "40%", "name", "usage")),
                                "tabs", List.of(m("key", "memory", "label", "内存")),
                                "series", List.of(m("data", List.of(m("time", "10:00", "value", 70), m("time", "10:30", "value", 75)), "name", "usage"))),
                        "network", m("active", "network",
                                "stats", List.of(m("avg", "8KB/s", "max", "50KB/s", "min", "0KB/s", "name", "throughput")),
                                "tabs", List.of(m("key", "network", "label", "网络")),
                                "series", List.of(m("data", List.of(m("time", "10:00", "value", 8)), "name", "throughput")))));
    }

    private Map<String, Object> processMemory() {
        return m("host", "win-srv-01",
                "focusProcess", m("commandLine", "powershell.exe -EncodedCommand SGVsbG8=", "cpu", "12%", "depth", 0,
                        "id", "p-1", "memory", "120MB", "name", "powershell.exe", "network", "10.0.1.12:51012->203.0.113.99:443",
                        "parentId", "p-0", "parentName", "winword.exe", "pid", 1234, "risk", "high", "signed", false,
                        "startTime", "2026-07-12 10:23:00", "user", "admin01"),
                "processes", List.of(
                        m("commandLine", "powershell.exe -EncodedCommand SGVsbG8=", "cpu", "12%", "depth", 0, "id", "p-1",
                                "memory", "120MB", "name", "powershell.exe", "network", "外联", "parentId", "p-0",
                                "parentName", "winword.exe", "pid", 1234, "risk", "high", "signed", false,
                                "startTime", "2026-07-12 10:23:00", "user", "admin01"),
                        m("commandLine", "svchost.exe -k netsvcs", "cpu", "3%", "depth", 1, "id", "p-2",
                                "memory", "40MB", "name", "svchost.exe", "network", "-", "parentId", "p-0",
                                "parentName", "services.exe", "pid", 5678, "risk", "none", "signed", true,
                                "startTime", "2026-07-10 08:00:00", "user", "SYSTEM")),
                "memoryRegions", List.of(
                        m("address", "0x7ffe0000", "entropy", "7.8", "label", "可疑注入区域", "notes", List.of("RWX 权限"),
                                "permissions", "RWX", "region", "heap", "signature", "无数字签名", "size", "2MB", "verdict", "可疑"),
                        m("address", "0x7ffd0000", "entropy", "3.2", "label", "正常区域", "notes", List.of(),
                                "permissions", "R", "region", "stack", "signature", "已签名", "size", "1MB", "verdict", "正常")),
                "connections", List.of(m("address", "203.0.113.99:443", "destination", "c2.evil.net", "label", "C2",
                        "process", "powershell.exe", "protocol", "HTTPS", "received", "200KB", "sent", "2.1MB", "verdict", "alert")),
                "yara", m("duration", "45s",
                        "hits", List.of(m("count", 2, "name", "mimikatz_sig", "targets", List.of("powershell.exe"))),
                        "scannedAt", "2026-07-12 10:24:00", "scope", "全进程"),
                "yaraHits", m("hits", List.of(m("rule", "mimikatz_sig", "severity", "critical", "summary", "内存命中 mimikatz 特征")),
                        "scannedRegions", 128));
    }

    private Map<String, Object> behavior() {
        return m("subject", "win-srv-01", "summary", m("driftScore", 82, "period", "近7天"),
                "timeline", List.of(
                        m("actor", "admin01", "detail", "执行 PowerShell 编码命令", "linkedAlert", "rt-1", "riskDelta", 20,
                                "time", "2026-07-12 10:23:00", "title", "PowerShell 执行", "type", "process"),
                        m("actor", "admin01", "detail", "lsass 内存读取", "linkedAlert", "rt-3", "riskDelta", 25,
                                "time", "2026-07-12 10:18:00", "title", "凭据访问", "type", "memory"),
                        m("actor", "admin01", "detail", "RDP 横向", "linkedAlert", "rt-4", "riskDelta", 15,
                                "time", "2026-07-12 10:15:00", "title", "横向移动", "type", "network")),
                "graphNodes", List.of(
                        m("id", "bh-n1", "label", "PowerShell", "risk", "high", "type", "process"),
                        m("id", "bh-n2", "label", "lsass", "risk", "high", "type", "process"),
                        m("id", "bh-n3", "label", "RDP", "risk", "medium", "type", "network")),
                "graphLinks", List.of(
                        m("from", "bh-n1", "label", "调用", "source", "bh-n1", "target", "bh-n2", "to", "bh-n2", "type", "access"),
                        m("from", "bh-n1", "label", "触发", "source", "bh-n1", "target", "bh-n3", "to", "bh-n3", "type", "trigger")),
                "baselineDrifts", List.of(
                        m("baseline", "0", "current", "12", "dimension", "进程", "drift", "+12", "entity", "win-srv-01",
                                "metric", "PowerShell 调用次数", "normal", "0", "observed", "12", "risk", "high"),
                        m("baseline", "0", "current", "1", "dimension", "内存", "drift", "+1", "entity", "win-srv-01",
                                "metric", "lsass 读取", "normal", "0", "observed", "1", "risk", "high")));
    }

    private Map<String, Object> sandbox() {
        return m("activeDetonations", 2, "highRiskSamples", 3,
                "samples", List.of(
                        m("file", "invoice.exe", "fileName", "invoice.exe", "id", "sb-s1",
                                "md5", "d41d8cd98f00b204e9800998ecf8427e", "risk", "high", "sampleId", "SAM-001",
                                "score", 88, "source", "邮件附件", "status", "finished", "submittedAt", "2026-07-12 09:00:00", "verdict", "恶意"),
                        m("file", "report.docm", "fileName", "report.docm", "id", "sb-s2",
                                "md5", "a750191a1d7f91d7d80eef5b4d8e7c5e", "risk", "medium", "sampleId", "SAM-002",
                                "score", 62, "source", "邮件附件", "status", "analyzing", "submittedAt", "2026-07-12 09:30:00", "verdict", "可疑")),
                "behaviorTimeline", List.of(
                        m("detail", "释放 invoice.exe", "phase", "初始", "stage", "1", "time", "09:01:00"),
                        m("detail", "外联 c2.evil.net", "phase", "网络", "stage", "2", "time", "09:02:00"),
                        m("detail", "修改注册表自启", "phase", "持久化", "stage", "3", "time", "09:03:00")),
                "summary", m("droppedFiles", 2, "maliciousDomains", 1, "outboundConnections", 3, "verdict", "恶意"),
                "verdictStats", List.of(
                        m("label", "恶意", "value", 3),
                        m("label", "可疑", "value", 2),
                        m("label", "干净", "value", 5)));
    }

    private Map<String, Object> cloudContainer() {
        return m("clusters", List.of(
                        m("cloud", "阿里云", "critical", 2, "clusterName", "prod-cluster", "id", "cl-1",
                                "kubernetesVersion", "1.28", "name", "prod-cluster", "namespace", "default",
                                "nodes", 5, "pods", 42, "runtime", "containerd", "runtimeThreats", 3,
                                "status", "warning", "vulnerabilities", 8, "workloadCount", 42)),
                "compliance", List.of(m("checked", true, "label", "CIS 基线"), m("checked", false, "label", "网络策略")),
                "image", m("findings", List.of(m("image", "nginx:1.21", "issue", "CVE-2026-1234", "packageName", "nginx",
                                "severity", "high", "title", "高危漏洞")),
                        "imageName", "nginx:1.21", "scannedAt", "2026-07-12 08:00:00", "scanner", "trivy",
                        "summary", m("critical", 1, "high", 2, "low", 3, "medium", 4)),
                "imageScan", m("findings", List.of(m("image", "nginx:1.21", "issue", "CVE-2026-1234",
                                "packageName", "nginx", "severity", "high")), "scanned", 5),
                "runtimeThreats", List.of(m("container", "app-7c9d", "id", "rt-c1", "namespace", "default",
                        "node", "node-1", "pod", "app-7c9d-x", "rule", "容器逃逸可疑", "severity", "critical", "time", "2026-07-12 10:00:00")),
                "stats", m("clusters", 1, "imageVulnerabilities", 10, "pods", 42, "runtimeThreats", 3));
    }

    private Map<String, Object> cloudDiscovery() {
        return m("assets", List.of(
                        m("account", "主账号", "assetName", "prod-rds", "assetType", "RDS", "cloud", "阿里云",
                                "exposure", "low", "id", "ca-1", "posture", "合规", "region", "cn-hangzhou",
                                "risk", "low", "service", "RDS", "status", "normal"),
                        m("account", "主账号", "assetName", "public-bastion", "assetType", "ECS", "cloud", "阿里云",
                                "exposure", "high", "id", "ca-2", "posture", "暴露", "region", "cn-hangzhou",
                                "risk", "high", "service", "ECS", "status", "critical")),
                "findings", List.of(
                        m("action", "限制暴露", "detail", "public-bastion 暴露公网 22 端口", "title", "公网暴露风险"),
                        m("action", "开启加密", "detail", "prod-rds 未开启存储加密", "title", "加密缺失")),
                "stats", m("criticalAssets", 1, "internetExposed", 1, "totalAssets", 2, "weakConfigurations", 1));
    }

    private Map<String, Object> cloudServerless() {
        return m("findings", List.of(
                        m("detail", "函数权限过大", "severity", "high", "title", "过度权限"),
                        m("detail", "触发器公网暴露", "severity", "medium", "title", "公网触发")),
                "functions", List.of(m("account", "主账号", "functionName", "order-processor", "id", "fn-1",
                        "invocations24h", 1200, "lastInvoke", "2026-07-12 10:00:00", "name", "order-processor",
                        "permissions", "读写 RDS+OSS", "risk", "high", "runtime", "Node.js", "status", "warning",
                        "triggers", List.of("HTTP", "OSS"))),
                "stats", m("functions", 1, "highRiskFunctions", 1, "publicTriggers", 1, "runtimeAlerts", 2),
                "timeline", List.of(
                        m("detail", "权限评估", "stage", "1", "time", "10:00:00"),
                        m("detail", "触发器检查", "stage", "2", "time", "10:01:00")));
    }
}

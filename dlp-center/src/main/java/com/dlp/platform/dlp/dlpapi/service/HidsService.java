package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HIDS（主机入侵检测）前端服务（对接 apps/web-antd/src/api/dlp/hids.ts）。
 * 主机/agent 从真实 AgentRegistry 派生；检测/FIM/漂移/策略等为代表性种子数据。
 */
@Service
public class HidsService {

    private final AgentRegistry agentRegistry;
    private final TenantGuard guard;

    public HidsService(AgentRegistry agentRegistry, TenantGuard guard) {
        this.agentRegistry = agentRegistry;
        this.guard = guard;
    }

    public Map<String, Object> bootstrap() {
        String tenantId = guard.currentTenantId();
        List<AgentSummary> agents = agentRegistry.list(tenantId);
        List<Map<String, Object>> agentList = new ArrayList<>();
        int i = 0;
        for (AgentSummary a : agents) {
            agentList.add(agent(a, i++));
        }
        if (agentList.isEmpty()) {
            agentList.add(agent(null, 0));
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("coverage", "96%");
        summary.put("protectedHosts", agentList.size());
        summary.put("highRiskAgents", 1);
        summary.put("integrityPolicies", 3);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("summary", summary);
        r.put("agents", agentList);
        r.put("detections", detections());
        r.put("fimEvents", fimEvents());
        r.put("driftItems", driftItems());
        r.put("responseCards", responseCards());
        r.put("liveQuery", "SELECT * FROM sys_processes WHERE name LIKE '%powershell%';");
        r.put("yaraRule", "rule suspicious_packed { strings: $a = \"MZ\" condition: $a }");
        r.put("policyPack", policyPack());
        return r;
    }

    public Map<String, Object> detail(String id) {
        Map<String, Object> det = detection(id);
        Map<String, Object> hostProfile = new LinkedHashMap<>();
        hostProfile.put("criticality", "高");
        hostProfile.put("businessUnit", "财务部");
        hostProfile.put("exposure", "内网+互联网");
        hostProfile.put("posture", "需加固");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("detection", det);
        r.put("hostProfile", hostProfile);
        r.put("evidenceBlocks", List.of(
                evidence("进程链", List.of("powershell.exe → cmd.exe → whoami", "PID 4521")),
                evidence("网络连接", List.of("203.0.113.10:443 ESTABLISHED")),
                evidence("文件改动", List.of("C:\\Users\\public\\dl.dll 新增"))));
        r.put("timeline", List.of(
                timeline("2026-07-25T02:00:00Z", "检测", "可疑 PowerShell 执行", "detection"),
                timeline("2026-07-25T02:01:00Z", "响应", "自动隔离主机", "response"),
                timeline("2026-07-25T02:02:00Z", "网络", "外联阻断", "network")));
        r.put("responsePlan", List.of(
                Map.of("title", "隔离主机", "owner", "李四", "status", "进行中", "actions", List.of("断网", "取证")),
                Map.of("title", "清除持久化", "owner", "李四", "status", "待处理", "actions", List.of("排查计划任务", "排查注册表"))));
        r.put("related", List.of(
                Map.of("label", "关联告警", "value", "al-8", "route", "/dlp/alerts/al-8"),
                Map.of("label", "关联事件", "value", "ic-5", "route", "/dlp/incidents/ic-5")));
        return r;
    }

    public Map<String, Object> savePolicy(Map<String, Object> policy) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("policy", policy == null ? Map.of() : policy);
        r.put("message", "策略已保存（草稿）");
        return r;
    }

    public Map<String, Object> publishPolicy(Map<String, Object> policy) {
        Map<String, Object> p = policy == null ? new LinkedHashMap<>() : new LinkedHashMap<>(policy);
        p.put("status", "published");
        p.put("version", bump(String.valueOf(p.getOrDefault("version", "1.0"))));
        p.put("lastPublishedAt", "2026-07-25T08:00:00Z");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("policy", p);
        r.put("message", "策略已发布");
        return r;
    }

    public Map<String, Object> clonePolicy(String id, String name) {
        Map<String, Object> p = defaultPolicy("hids-" + id + "-clone", name == null ? "克隆策略" : name);
        p.put("status", "draft");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("policy", p);
        r.put("message", "策略已克隆");
        return r;
    }

    public Map<String, Object> action(String action, String target, String type) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("message", switch (action == null ? "" : action) {
            case "isolate" -> "已隔离主机：" + (target == null ? "" : target);
            case "contain" -> "已遏制：" + (target == null ? "" : target);
            case "live_query", "query" -> "Live Query 已下发：" + (target == null ? "" : target);
            case "hunt" -> "狩猎任务已启动：" + (type == null ? "" : type);
            case "deploy" -> "策略已下发至：" + (target == null ? "" : target);
            default -> "已执行：" + action;
        });
        return r;
    }

    // ---- seed ----

    private Map<String, Object> agent(AgentSummary a, int idx) {
        Map<String, Object> e = new LinkedHashMap<>();
        String host = a == null ? "host-01" : a.host();
        e.put("id", a == null ? "ha-1" : a.agentId());
        e.put("host", host);
        e.put("owner", userFor(host));
        e.put("os", a == null ? "Linux" : (a.platform() == null ? "Linux" : a.platform()));
        e.put("status", a != null && "offline".equalsIgnoreCase(a.status()) ? "offline" : (idx == 1 ? "degraded" : "healthy"));
        e.put("riskScore", idx == 1 ? 78 : 12 + idx * 5);
        e.put("policy", idx == 1 ? "严格基线" : "标准基线");
        e.put("lastSeen", "2026-07-25T08:00:00Z");
        e.put("driftCount", idx == 1 ? 3 : 0);
        e.put("sensorVersion", "4.2.1");
        return e;
    }

    private List<Map<String, Object>> detections() {
        return List.of(
                det("hd-1", "可疑 PowerShell 编码执行", "rd-02.corp", "李四", "critical", "triaging", "execution", "T1059", "powershell -enc", List.of("进程链异常", "外联可疑IP"), List.of("隔离主机", "取证"), "sysmon", "al-8", "ic-5", "严格基线", "2026-07-25T02:00:00Z"),
                det("hd-2", "注册表持久化", "fin-01.corp", "张三", "high", "contained", "persistence", "T1547", "reg add HKCU...Run", List.of("Run 键新增"), List.of("清除键值"), "sysmon", null, null, "标准基线", "2026-07-24T18:00:00Z"),
                det("hd-3", "可疑凭证转储", "srv-db.corp", "admin", "critical", "new", "credential_access", "T1003", "lsadump.exe", List.of("进程名匹配", "ntds.dsi 访问"), List.of("阻断", "告警"), "sysmon", null, null, "严格基线", "2026-07-25T03:00:00Z"));
    }

    private Map<String, Object> detection(String id) {
        List<Map<String, Object>> all = detections();
        for (Map<String, Object> d : all) if (d.get("id").equals(id)) return d;
        return all.get(0);
    }

    private Map<String, Object> det(String id, String title, String host, String owner, String sev, String status,
                                   String tactic, String technique, String process, List<String> evidence,
                                   List<String> recommended, String sensor, String linkedAlert, String linkedIncident, String policy, String occurredAt) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("id", id); d.put("title", title); d.put("host", host); d.put("owner", owner);
        d.put("severity", sev); d.put("status", status); d.put("tactic", tactic);
        d.put("technique", technique); d.put("process", process); d.put("evidence", evidence);
        d.put("recommended", recommended); d.put("sensor", sensor);
        d.put("linkedAlertId", linkedAlert); d.put("linkedIncidentId", linkedIncident);
        d.put("policy", policy); d.put("occurredAt", occurredAt);
        return d;
    }

    private List<Map<String, Object>> fimEvents() {
        return List.of(
                Map.of("id", "fe-1", "host", "fin-01.corp", "filePath", "/etc/passwd", "changeType", "modified", "actor", "root", "policy", "系统文件", "severity", "high", "time", "2026-07-25T01:00:00Z"),
                Map.of("id", "fe-2", "host", "rd-01.corp", "filePath", "/opt/app/config.yml", "changeType", "created", "actor", "appuser", "policy", "应用配置", "severity", "medium", "time", "2026-07-24T20:00:00Z"),
                Map.of("id", "fe-3", "host", "srv-db.corp", "filePath", "/var/log/auth.log", "changeType", "deleted", "actor", "unknown", "policy", "日志", "severity", "critical", "time", "2026-07-25T03:10:00Z"));
    }

    private List<Map<String, Object>> driftItems() {
        return List.of(
                Map.of("id", "dr-1", "host", "rd-02.corp", "category", "内核参数", "current", "kernel.randomize_va_space=0", "baseline", "2", "severity", "high", "owner", "李四"),
                Map.of("id", "dr-2", "host", "rd-02.corp", "category", "监听端口", "current", "0.0.0.0:6667", "baseline", "(无)", "severity", "critical", "owner", "李四"),
                Map.of("id", "dr-3", "host", "fin-01.corp", "category", "SUID 文件", "current", "/usr/bin/find 新增", "baseline", "(无)", "severity", "medium", "owner", "张三"));
    }

    private List<Map<String, Object>> responseCards() {
        return List.of(
                Map.of("id", "rc-1", "title", "隔离主机", "desc", "断网并保留取证", "actions", List.of("断网", "快照内存")),
                Map.of("id", "rc-2", "title", "清除持久化", "desc", "排查并清除计划任务/注册表/服务", "actions", List.of("排查 cron", "排查 systemd")),
                Map.of("id", "rc-3", "title", "取证采集", "desc", "采集日志与样本", "actions", List.of("采集 auth.log", "采集进程树")));
    }

    private Map<String, Object> policyPack() {
        Map<String, Object> pack = new LinkedHashMap<>();
        pack.put("designPrinciples", List.of("最小权限", "默认拒绝", "可观测优先"));
        pack.put("policies", List.of(
                defaultPolicy("hids-p1", "标准主机基线"),
                defaultPolicy("hids-p2", "财务部严格基线"),
                defaultPolicy("hids-p3", "数据库主机基线")));
        return pack;
    }

    private Map<String, Object> defaultPolicy(String id, String name) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", id); p.put("name", name); p.put("status", "published"); p.put("version", "1.0");
        p.put("lastPublishedAt", "2026-07-15T08:00:00Z");
        p.put("posture", "L2 加固"); p.put("protectionMode", "detect_block");
        p.put("liveResponseMode", "approval"); p.put("sensorRing", "ring-1");
        p.put("baselineSchedule", "daily"); p.put("scriptControl", "strict");
        p.put("scope", "全部终端"); p.put("priority", "high");
        p.put("coverage", List.of(
                Map.of("ring", "ring-1", "hosts", 8, "prevention", "block", "exclusions", 2),
                Map.of("ring", "ring-2", "hosts", 4, "prevention", "alert", "exclusions", 0)));
        p.put("guardrails", List.of(
                Map.of("label", "特权命令", "value", "阻断"),
                Map.of("label", "外联未知IP", "value", "告警"),
                Map.of("label", "凭据转储", "value", "阻断")));
        p.put("controls", List.of("FIM", "进程审计", "网络外联", "特权命令"));
        p.put("fimBaseline", Map.of("frequency", "daily", "scanOnStart", true, "autoIgnore", "7d",
                "alertNewFiles", true, "monitoredPaths", List.of(
                        Map.of("path", "/etc", "target", "directory", "realtime", true, "whodata", true, "reportChanges", true, "checkAll", true, "recursionLevel", 4),
                        Map.of("path", "/opt/app", "target", "directory", "realtime", true)),
                "ignore", List.of("/var/log"), "noDiff", List.of()));
        p.put("ruleProfile", Map.of("localRuleFile", "/etc/wazuh/rules/local_rules.xml", "sourceRuleIds", List.of("r-1", "r-2"),
                "rules", List.of(Map.of("id", "r-1", "level", 10, "ifSid", "550", "field", "process", "operator", "contains", "value", "powershell", "description", "PowerShell 执行", "groups", List.of("execution")))));
        p.put("testCases", List.of(
                Map.of("id", "tc-1", "name", "PowerShell 检测", "result", "pass", "detail", "触发告警"),
                Map.of("id", "tc-2", "name", "凭据转储", "result", "pass", "detail", "触发阻断")));
        p.put("exceptions", List.of(
                Map.of("id", "ex-1", "scope", "rd-02.corp", "owner", "李四", "expiresAt", "2026-08-01T00:00:00Z", "reason", "研发测试")));
        return p;
    }

    private Map<String, Object> evidence(String title, List<String> items) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("title", title);
        e.put("items", items);
        return e;
    }

    private Map<String, Object> timeline(String time, String title, String detail, String type) {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("time", time); t.put("title", title); t.put("detail", detail); t.put("type", type);
        return t;
    }

    private static String userFor(String host) {
        if (host == null) return "admin";
        if (host.contains("fin-01")) return "张三";
        if (host.contains("rd")) return "李四";
        if (host.contains("hr")) return "李四";
        return "admin";
    }

    private static String bump(String v) {
        if (v == null || v.isBlank()) return "1.0";
        String[] p = v.split("\\.");
        if (p.length < 2) return v + ".1";
        try {
            int m = Integer.parseInt(p[p.length - 1]);
            p[p.length - 1] = String.valueOf(m + 1);
            return String.join(".", p);
        } catch (NumberFormatException ex) {
            return v + ".1";
        }
    }
}

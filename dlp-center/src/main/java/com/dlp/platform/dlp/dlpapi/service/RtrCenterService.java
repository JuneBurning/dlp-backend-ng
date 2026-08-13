package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RTR（实时响应）中心前端服务（对接 apps/web-antd/src/api/dlp/rtr-center.ts）。
 * 会话主机从真实 AgentRegistry 派生；命令历史/采集任务/playbook 为种子数据。
 * 会话态内存存储（@Service 单例）。
 */
@Service
public class RtrCenterService {

    private final AgentRegistry agentRegistry;
    private final TenantGuard guard;
    private final Map<String, Map<String, Object>> sessions = new ConcurrentHashMap<>();

    public RtrCenterService(AgentRegistry agentRegistry, TenantGuard guard) {
        this.agentRegistry = agentRegistry;
        this.guard = guard;
    }

    public Map<String, Object> bootstrap(String keyword, String platform, String severity, String status) {
        String tenantId = guard.currentTenantId();
        ensureSessions(tenantId);
        List<Map<String, Object>> filtered = new ArrayList<>(sessions.values()).stream()
                .filter(s -> keyword == null || keyword.isBlank()
                        || contains(str(s.get("host")), keyword) || contains(str(s.get("owner")), keyword))
                .filter(s -> platform == null || platform.isBlank() || platform.equalsIgnoreCase(str(s.get("platform"))))
                .filter(s -> severity == null || severity.isBlank() || severity.equalsIgnoreCase(str(s.get("severity"))))
                .filter(s -> status == null || status.isBlank() || status.equalsIgnoreCase(str(s.get("status"))))
                .sorted(Comparator.comparing(s -> str(s.get("lastHeartbeat")), Comparator.reverseOrder()))
                .toList();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", filtered.size());
        summary.put("active", filtered.stream().filter(s -> "active".equals(s.get("status"))).count());
        summary.put("collecting", filtered.stream().filter(s -> "collecting".equals(s.get("status"))).count());
        summary.put("contained", filtered.stream().filter(s -> "contained".equals(s.get("status"))).count());
        summary.put("restored", filtered.stream().filter(s -> "restored".equals(s.get("status"))).count());

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("summary", summary);
        r.put("sessions", filtered);
        r.put("playbookCatalog", playbookCatalog());
        return r;
    }

    public Map<String, Object> sessionDetail(String id) {
        ensureSessions(guard.currentTenantId());
        Map<String, Object> s = sessions.get(id);
        if (s == null) s = sessions.values().stream().findFirst().orElseGet(() -> ensureSessions(guard.currentTenantId()).get(0));
        Map<String, Object> detail = new LinkedHashMap<>(s);
        detail.put("allowedActions", List.of("run-command", "collect-triage", "contain-host", "release-host", "run-playbook"));
        detail.put("guardrails", List.of("命令需审批", "禁止数据外发", "操作全程审计"));
        detail.put("guardrailMode", "approval");
        detail.put("commandHistory", List.of(
                cmd("whoami", "admin", "root", "success", "2026-07-25T08:00:00Z"),
                cmd("ps aux | grep evil", "admin", "PID 4521 evil.exe", "success", "2026-07-25T08:01:00Z")));
        detail.put("collectionTasks", List.of(
                Map.of("id", "ct-1", "title", "内存镜像", "status", "running", "eta", "2m", "artifacts", List.of("memory.dmp")),
                Map.of("id", "ct-2", "title", "进程树", "status", "completed", "eta", "0s", "artifacts", List.of("pstree.txt"))));
        detail.put("playbooks", playbookCatalog());
        Map<String, Object> liveState = new LinkedHashMap<>();
        liveState.put("connectivity", "online");
        liveState.put("sensorVersion", "4.2.1");
        liveState.put("shell", "powershell");
        liveState.put("tunnelMode", "tls");
        detail.put("liveState", liveState);
        detail.put("evidenceLinks", List.of(
                Map.of("id", "el-1", "label", "关联证据", "value", "ev-4", "route", "/dlp/evidence-center/ev-4"),
                Map.of("id", "el-2", "label", "关联事件", "value", str(s.get("linkedIncidentId")), "route", "/dlp/incidents/" + str(s.get("linkedIncidentId")))));
        return detail;
    }

    public Map<String, Object> executeAction(String id, Map<String, Object> payload) {
        ensureSessions(guard.currentTenantId());
        String action = payload == null ? "" : str(payload.get("action"));
        Map<String, Object> s = sessions.get(id);
        String message = switch (action) {
            case "run-command" -> "已执行命令：" + (payload == null ? "" : str(payload.get("command")));
            case "collect-triage" -> "已下发分诊采集";
            case "contain-host" -> { if (s != null) s.put("status", "contained"); yield "已遏制主机"; }
            case "release-host" -> { if (s != null) s.put("status", "restored"); yield "已释放主机"; }
            case "run-playbook" -> "已执行 playbook：" + (payload == null ? "" : str(payload.get("playbookId")));
            default -> "已执行动作：" + action;
        };
        return Map.of("success", true, "message", message);
    }

    public Map<String, Object> batch(Map<String, Object> payload) {
        ensureSessions(guard.currentTenantId());
        String action = payload == null ? "" : str(payload.get("action"));
        @SuppressWarnings("unchecked")
        List<String> ids = payload != null && payload.get("ids") instanceof List ? (List<String>) payload.get("ids") : List.of();
        int count = 0;
        for (String i : ids) {
            Map<String, Object> s = sessions.get(i);
            if (s != null) {
                if ("contain-host".equals(action)) s.put("status", "contained");
                if ("release-host".equals(action)) s.put("status", "restored");
                count++;
            }
        }
        return Map.of("success", true, "count", count);
    }

    // ---- helpers ----

    private List<Map<String, Object>> ensureSessions(String tenantId) {
        if (!sessions.isEmpty()) return new ArrayList<>(sessions.values());
        List<AgentSummary> agents = agentRegistry.list(tenantId);
        int i = 0;
        for (AgentSummary a : agents) {
            sessions.put("rtr-" + (i + 1), session("rtr-" + (i + 1), a, i));
            i++;
        }
        if (sessions.isEmpty()) {
            sessions.put("rtr-1", session("rtr-1", null, 0));
        }
        return new ArrayList<>(sessions.values());
    }

    private Map<String, Object> session(String id, AgentSummary a, int idx) {
        Map<String, Object> s = new LinkedHashMap<>();
        String host = a == null ? "rd-02.corp" : a.host();
        s.put("id", id);
        s.put("host", host);
        s.put("owner", userFor(host));
        s.put("platform", a != null && "offline".equalsIgnoreCase(a.status()) ? "linux" : (idx % 2 == 0 ? "linux" : "windows"));
        s.put("status", switch (idx % 4) { case 0 -> "active"; case 1 -> "collecting"; case 2 -> "contained"; default -> "restored"; });
        s.put("severity", idx == 0 ? "critical" : (idx == 1 ? "high" : "medium"));
        s.put("riskScore", 50 + idx * 12);
        s.put("source", idx % 2 == 0 ? "HIDS" : "SOAR");
        s.put("queue", "high-priority");
        s.put("guardrailMode", "approval");
        s.put("linkedDetection", "hd-" + (idx + 1));
        s.put("linkedIncidentId", idx == 0 ? "ic-5" : null);
        s.put("pendingActions", idx == 0 ? 2 : 0);
        s.put("lastHeartbeat", "2026-07-25T08:0" + idx + ":00Z");
        return s;
    }

    private List<Map<String, Object>> playbookCatalog() {
        return List.of(
                Map.of("id", "rtr-pb-1", "name", "主机遏制与取证", "desc", "断网+内存+进程树", "target", "受感染终端", "approval", "二级审批"),
                Map.of("id", "rtr-pb-2", "name", "凭据转储排查", "desc", "排查 lsass/ntds 访问", "target", "域控/数据库", "approval", "二级审批"),
                Map.of("id", "rtr-pb-3", "name", "持久化清除", "desc", "排查计划任务/注册表/服务", "target", "终端", "approval", "一级审批"));
    }

    private static Map<String, Object> cmd(String command, String actor, String output, String status, String time) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("id", UUID.randomUUID().toString());
        c.put("command", command); c.put("actor", actor); c.put("output", output);
        c.put("status", status); c.put("time", time);
        return c;
    }

    private static String userFor(String host) {
        if (host == null) return "admin";
        if (host.contains("fin")) return "张三";
        if (host.contains("rd")) return "李四";
        return "admin";
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
    private static boolean contains(String hay, String needle) { return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase()); }
}

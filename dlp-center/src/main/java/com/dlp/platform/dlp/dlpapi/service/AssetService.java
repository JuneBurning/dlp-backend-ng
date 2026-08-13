package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.AssetApi;
import com.dlp.platform.dlp.dlpapi.repository.AppControlPolicyEntity;
import com.dlp.platform.dlp.dlpapi.repository.AppControlPolicyJpaRepository;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DLP 资产服务（对接 /dlp/assets/*）。
 * 资产列表 = 真 AgentRegistry（合并运行时：模拟 agent 真接入的终端，非硬编码 a-1..a-5）；
 * 软件目录/管控队列/上下文 = 静态种子；应用管控策略 CRUD = JPA（PostgreSQL，design.md §3.12）。
 */
@Service
public class AssetService {

    private final AppControlPolicyJpaRepository policyRepo;
    private final AgentRegistry agentRegistry;
    private final TenantGuard guard;

    public AssetService(AppControlPolicyJpaRepository policyRepo, AgentRegistry agentRegistry, TenantGuard guard) {
        this.policyRepo = policyRepo;
        this.agentRegistry = agentRegistry;
        this.guard = guard;
    }

    public Map<String, Object> list(String group, String keyword, String os, String riskLevel,
                                    String status, String user) {
        String tenantId = guard.currentTenantId();
        List<Map<String, Object>> all = new ArrayList<>();
        for (AgentSummary a : agentRegistry.list(tenantId)) {
            all.add(agentToAsset(a));
        }
        List<Map<String, Object>> filtered = new ArrayList<>(all.stream()
                .filter(x -> group == null || group.isBlank() || group.equals(x.get("group")))
                .filter(x -> os == null || os.isBlank() || os.equalsIgnoreCase(String.valueOf(x.get("os")).toLowerCase()))
                .filter(x -> riskLevel == null || riskLevel.isBlank() || riskLevel.equalsIgnoreCase(String.valueOf(x.get("riskLevel"))))
                .filter(x -> status == null || status.isBlank() || status.equalsIgnoreCase(String.valueOf(x.get("status"))))
                .filter(x -> user == null || user.isBlank() || user.equals(x.get("user")))
                .filter(x -> keyword == null || keyword.isBlank() || String.valueOf(x.get("hostname")).toLowerCase().contains(keyword.toLowerCase()))
                .toList());
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", all.size());
        stats.put("online", all.stream().filter(x -> "online".equals(x.get("status"))).count());
        stats.put("offline", all.stream().filter(x -> "offline".equals(x.get("status"))).count());
        stats.put("quarantined", all.stream().filter(x -> "quarantined".equals(x.get("status"))).count());
        stats.put("totalAlerts", 48);
        stats.put("avgRiskScore", 66.4);
        stats.put("byOs", Map.of("windows", all.stream().filter(x -> String.valueOf(x.get("os")).toLowerCase().contains("window")).count(),
                "linux", all.stream().filter(x -> String.valueOf(x.get("os")).toLowerCase().contains("linux")).count(),
                "macos", all.stream().filter(x -> String.valueOf(x.get("os")).toLowerCase().contains("mac")).count()));
        stats.put("groups", List.of("财务部", "研发部", "HR部", "法务部"));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", filtered);
        r.put("stats", stats);
        return r;
    }

    /** 真 agent → 资产行（host→部门/使用人映射）。 */
    private static Map<String, Object> agentToAsset(AgentSummary a) {
        String host = a.host() == null ? "" : a.host();
        return asset(a.agentId(), host, a.status() == null ? "offline" : a.status(),
                a.platform() == null ? "Windows" : a.platform(),
                orgFor(host), userFor(host), riskFor(host), scoreFor(host),
                osShort(a.platform()), "北京");
    }

    public Map<String, Object> softwareCatalog(String group, String keyword) {
        List<Map<String, Object>> items = List.of(
                Map.of("appName", "Chrome", "vendor", "Google", "version", "120.0", "category", "browser", "user", "u-alice", "endpoint", "host-fin-01", "risk", "allowed", "installedAt", "2026-01-10"),
                Map.of("appName", "TeamViewer", "vendor", "TeamViewer", "version", "15.0", "category", "remote", "user", "u-bob", "endpoint", "host-rd-02", "risk", "high", "installedAt", "2026-02-01"),
                Map.of("appName", "VSCode", "vendor", "Microsoft", "version", "1.85", "category", "dev", "user", "u-bob", "endpoint", "host-rd-02", "risk", "allowed", "installedAt", "2026-01-15"),
                Map.of("appName", "WeChat", "vendor", "Tencent", "version", "3.9", "category", "im", "user", "u-carol", "endpoint", "host-hr-01", "risk", "watch", "installedAt", "2026-01-20"));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        return r;
    }

    public Map<String, Object> appControlQueue(String group, String keyword) {
        List<Map<String, Object>> items = List.of(
                Map.of("endpoint", "host-rd-02", "user", "u-bob", "riskyCount", 3, "primaryRisk", "未授权软件", "riskLevel", "critical", "alerts", 12, "policyHint", "建议阻断 TeamViewer"),
                Map.of("endpoint", "host-hr-01", "user", "u-carol", "riskyCount", 1, "primaryRisk", "IM 外发", "riskLevel", "high", "alerts", 5, "policyHint", "监控 WeChat"));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        return r;
    }

    public Map<String, Object> appControlPolicies(String group, String keyword) {
        String tenantId = guard.currentTenantId();
        List<Map<String, Object>> items = policyRepo.findByTenantId(tenantId).stream()
                .map(this::toPolicyRow)
                .filter(p -> keyword == null || keyword.isBlank() || String.valueOf(p.get("appName")).toLowerCase().contains(keyword.toLowerCase()))
                .toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        return r;
    }

    public Map<String, Object> assetContext(String id) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("coverage", "92%");
        r.put("unauthorizedCount", 2);
        r.put("installedApps", List.of(
                Map.of("name", "Chrome", "vendor", "Google", "version", "120", "category", "browser", "risk", "allowed", "installedAt", "2026-01-10"),
                Map.of("name", "VSCode", "vendor", "Microsoft", "version", "1.85", "category", "dev", "risk", "allowed", "installedAt", "2026-01-15")));
        r.put("riskyApps", List.of(
                Map.of("name", "TeamViewer", "vendor", "TeamViewer", "version", "15", "category", "remote", "risk", "high", "installedAt", "2026-02-01")));
        r.put("timeline", List.of(
                Map.of("time", "2026-03-10 10:00", "title", "未授权软件告警", "detail", "检测到 TeamViewer 运行"),
                Map.of("time", "2026-03-10 09:30", "title", "USB 接入", "detail", "USB 存储设备接入")));
        return r;
    }

    public Map<String, Object> createAppControlPolicy(AssetApi.CreateAppControlPolicyPayload payload) {
        if (payload == null || payload.appName() == null) {
            throw new com.dlp.platform.common.exception.ValidationException(
                    com.dlp.platform.common.api.ErrorCode.MISSING_PARAMETER, "appName 不能为空");
        }
        AppControlPolicyEntity e = new AppControlPolicyEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        e.setAppName(payload.appName());
        e.setAction(payload.action() == null ? "monitor" : payload.action());
        e.setEndpoint(payload.endpoint());
        e.setReason(payload.reason());
        e.setRiskLevel("high");
        e.setStatus("active");
        e.setUser("admin");
        e.setCreatedAt(Instant.now());
        policyRepo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", e.getId());
        r.put("success", true);
        return r;
    }

    private Map<String, Object> toPolicyRow(AppControlPolicyEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("appName", e.getAppName());
        m.put("action", e.getAction());
        m.put("endpoint", e.getEndpoint());
        m.put("reason", e.getReason());
        m.put("riskLevel", e.getRiskLevel());
        m.put("status", e.getStatus());
        m.put("user", e.getUser());
        m.put("createdAt", e.getCreatedAt() == null ? null : e.getCreatedAt().toString());
        return m;
    }

    private static Map<String, Object> asset(String id, String hostname, String status, String os,
                                              String dept, String user, String riskLevel, int riskScore,
                                              String osShort, String location) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("id", id);
        a.put("hostname", hostname);
        a.put("status", status);
        a.put("os", os);
        a.put("osVersion", os);
        a.put("department", dept);
        a.put("group", dept);
        a.put("user", user);
        a.put("riskLevel", riskLevel);
        a.put("riskScore", riskScore);
        a.put("ip", "10.0.0." + Math.abs(hostname.hashCode() % 200 + 10));
        a.put("mac", "AA:BB:CC:DD:EE:F" + id.charAt(id.length() - 1));
        a.put("location", location);
        a.put("tenantId", "t-default");
        a.put("tenantName", "默认租户");
        a.put("enrolledAt", "2026-01-01T00:00:00Z");
        a.put("lastSeen", "2026-03-10T08:00:00Z");
        a.put("agentStatus", status);
        a.put("agentVersion", "1.2.0");
        a.put("cpu", "8核");
        a.put("ram", "16GB");
        a.put("disk", "512GB");
        a.put("alerts", riskScore / 10);
        a.put("policies", 3);
        a.put("tags", List.of(dept, riskLevel));
        return a;
    }

    private static String orgFor(String host) {
        if (host == null) return "运营部";
        if (host.contains("fin")) return "财务部";
        if (host.contains("rd")) return "研发部";
        if (host.contains("hr")) return "HR部";
        if (host.contains("legal")) return "法务部";
        return "运营部";
    }

    private static String userFor(String host) {
        if (host == null) return "admin";
        if (host.contains("fin-01")) return "张三";
        if (host.contains("fin-02")) return "赵六";
        if (host.contains("rd")) return "王五";
        if (host.contains("hr")) return "李四";
        if (host.contains("legal")) return "周七";
        return "admin";
    }

    private static String riskFor(String host) {
        if (host == null) return "medium";
        if (host.contains("rd")) return "critical";
        if (host.contains("fin") || host.contains("legal")) return "high";
        return "medium";
    }

    private static int scoreFor(String host) {
        if (host == null) return 50;
        if (host.contains("rd")) return 92;
        if (host.contains("fin")) return 78;
        if (host.contains("legal")) return 70;
        if (host.contains("hr")) return 45;
        return 50;
    }

    private static String osShort(String platform) {
        if (platform == null) return "win";
        String p = platform.toLowerCase();
        if (p.contains("linux") || p.contains("ubuntu")) return "linux";
        if (p.contains("mac")) return "macos";
        return "win";
    }
}

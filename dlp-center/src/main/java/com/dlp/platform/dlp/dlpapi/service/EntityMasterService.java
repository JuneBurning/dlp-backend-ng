package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 被保护实体主数据前端服务（对接 apps/web-antd/src/api/dlp/entity-master.ts）。
 * 人员身份/账号凭据为种子主数据；设备终端从真实 AgentRegistry 派生；实体关联内存态。
 * 区别于 UEBA 画像（风险）与 assets/org（管控），本层为"主数据/清单 + 来源 + 归属 + 关联"视角。
 */
@Service
public class EntityMasterService {

    private final AgentRegistry agentRegistry;
    private final TenantGuard guard;
    private final List<Map<String, Object>> identities = new ArrayList<>();
    private final List<Map<String, Object>> accounts = new ArrayList<>();
    private final Map<String, Map<String, Object>> links = new ConcurrentHashMap<>();

    public EntityMasterService(AgentRegistry agentRegistry, TenantGuard guard) {
        this.agentRegistry = agentRegistry;
        this.guard = guard;
        seed();
    }

    private void seed() {
        identities.add(identity("id-1", "张三", "zhangsan@corp", "安全部", "SOC 分析师", "active", "ad", "ext-zs", 3, 2, 12, "low", true, "2026-07-25T08:00:00Z"));
        identities.add(identity("id-2", "李四", "lisi@corp", "安全部", "DLP 管理员", "active", "ad", "ext-ls", 4, 3, 28, "medium", true, "2026-07-25T08:00:00Z"));
        identities.add(identity("id-3", "王五", "wangwu@corp", "合规部", "审计员", "active", "hr", "ext-ww", 2, 1, 8, "low", false, "2026-07-24T08:00:00Z"));
        identities.add(identity("id-4", "赵六", "zhaoliu@corp", "财务部", "部门管理员", "left", "ad", "ext-zl", 1, 0, 45, "high", true, "2026-06-30T08:00:00Z"));
        identities.add(identity("id-5", "周七", "zhouqi@corp", "研发部", "外包", "active", "manual", "ext-zq", 2, 2, 60, "high", true, "2026-07-20T08:00:00Z"));

        accounts.add(account("ac-1", "zhangsan@corp", "email", "张三", false, "healthy", "ad", 10, "low", "2026-07-25T07:00:00Z"));
        accounts.add(account("ac-2", "lisi@corp", "email", "李四", false, "healthy", "ad", 20, "low", "2026-07-25T06:00:00Z"));
        accounts.add(account("ac-3", "CORP\\svc-dlp", "domain", null, true, "healthy", "ad", 35, "medium", "2026-07-25T03:00:00Z"));
        accounts.add(account("ac-4", "AKIA****1234", "aksk", "周七", false, "leaked", "scan", 88, "critical", "2026-07-22T14:00:00Z"));
        accounts.add(account("ac-5", "db_admin", "db", null, true, "expiring", "scan", 72, "high", "2026-07-23T02:00:00Z"));
        accounts.add(account("ac-6", "vpn-zhangsan", "vpn", "张三", false, "healthy", "agent", 15, "low", "2026-07-25T08:00:00Z"));

        links.put("ln-1", link("ln-1", "device", "fin-01.corp", "张三", 95, "login-correlation", false));
        links.put("ln-2", link("ln-2", "device", "rd-01.corp", "李四", 90, "sso", true));
        links.put("ln-3", link("ln-3", "account", "AKIA****1234", "周七", 80, "heuristic", false));
        links.put("ln-4", link("ln-4", "account", "db_admin", null, 60, "manual", false));
    }

    public Map<String, Object> stats() {
        String tenantId = guard.currentTenantId();
        long devices = agentRegistry.list(tenantId).size();
        long unmanaged = agentRegistry.list(tenantId).stream().filter(a -> a.status() == null).count();
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("identityCount", identities.size());
        s.put("deviceCount", devices);
        s.put("accountCount", accounts.size());
        s.put("unlinkedCount", 2);
        s.put("unmanagedDeviceCount", unmanaged);
        s.put("pendingLinkCount", links.values().stream().filter(l -> !Boolean.TRUE.equals(l.get("confirmed"))).count());
        s.put("lastSyncedAt", "2026-07-25T08:00:00Z");
        return s;
    }

    public Map<String, Object> identities(String keyword, String status) {
        List<Map<String, Object>> items = identities.stream()
                .filter(i -> keyword == null || keyword.isBlank()
                        || contains(str(i.get("displayName")), keyword) || contains(str(i.get("email")), keyword))
                .filter(i -> status == null || status.isBlank() || status.equalsIgnoreCase(str(i.get("status"))))
                .toList();
        return Map.of("items", items, "total", items.size());
    }

    public Map<String, Object> devices(String keyword, String agentStatus) {
        String tenantId = guard.currentTenantId();
        List<Map<String, Object>> items = agentRegistry.list(tenantId).stream()
                .map(a -> device(a))
                .filter(d -> keyword == null || keyword.isBlank() || contains(str(d.get("hostname")), keyword) || contains(str(d.get("ownerName")), keyword))
                .filter(d -> agentStatus == null || agentStatus.isBlank() || agentStatus.equalsIgnoreCase(str(d.get("agentStatus"))))
                .toList();
        List<Map<String, Object>> result = items.isEmpty() ? List.of(device(null)) : items;
        return Map.of("items", result, "total", result.size());
    }

    public Map<String, Object> accounts(String keyword, String type) {
        List<Map<String, Object>> items = accounts.stream()
                .filter(a -> keyword == null || keyword.isBlank() || contains(str(a.get("principal")), keyword) || contains(str(a.get("ownerName")), keyword))
                .filter(a -> type == null || type.isBlank() || type.equalsIgnoreCase(str(a.get("type"))))
                .toList();
        return Map.of("items", items, "total", items.size());
    }

    public Map<String, Object> links(String confirmed) {
        List<Map<String, Object>> items = links.values().stream()
                .filter(l -> confirmed == null || confirmed.isBlank()
                        || (confirmed.equalsIgnoreCase("true") == Boolean.TRUE.equals(l.get("confirmed"))))
                .toList();
        return Map.of("items", items, "total", items.size());
    }

    public Map<String, Object> confirmLink(String id) {
        Map<String, Object> l = links.get(id);
        boolean confirmed = false;
        if (l != null) {
            l.put("confirmed", true);
            confirmed = true;
        }
        return Map.of("id", id, "confirmed", confirmed);
    }

    // ---- helpers ----
    private Map<String, Object> identity(String id, String name, String email, String org, String title,
                                        String status, String source, String externalId, int ac, int dc,
                                        int risk, String tone, boolean special, String lastSynced) {
        Map<String, Object> i = new LinkedHashMap<>();
        i.put("id", id); i.put("displayName", name); i.put("email", email);
        i.put("orgUnit", org); i.put("title", title); i.put("status", status);
        i.put("source", source); i.put("externalId", externalId);
        i.put("linkedAccountCount", ac); i.put("linkedDeviceCount", dc);
        i.put("riskScore", risk); i.put("tone", tone); i.put("special", special);
        i.put("lastSyncedAt", lastSynced); i.put("profileId", id);
        return i;
    }

    private Map<String, Object> device(AgentSummary a) {
        Map<String, Object> d = new LinkedHashMap<>();
        String host = a == null ? "fin-01.corp" : a.host();
        d.put("id", a == null ? "dev-1" : a.agentId());
        d.put("hostname", host);
        d.put("ownerName", ownerFor(host));
        d.put("orgUnit", orgFor(host));
        d.put("os", a == null ? "Windows 11" : (a.platform() == null ? "Windows 11" : a.platform()));
        d.put("fingerprint", "fp-" + (a == null ? "1" : a.agentId()));
        d.put("agentStatus", a == null ? "online" : (a.status() == null ? "unmanaged" : a.status()));
        d.put("compliant", true);
        d.put("trustScore", 75);
        d.put("tone", "low");
        d.put("source", "agent");
        d.put("lastSeen", a == null ? "2026-07-25T08:00:00Z" : (a.lastSeen() == null ? null : a.lastSeen().toString()));
        d.put("profileId", d.get("id"));
        return d;
    }

    private Map<String, Object> account(String id, String principal, String type, String owner,
                                       boolean privileged, String health, String source, int risk, String tone, String lastActive) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("id", id); a.put("principal", principal); a.put("type", type);
        a.put("ownerName", owner); a.put("privileged", privileged);
        a.put("credentialHealth", health); a.put("source", source);
        a.put("riskScore", risk); a.put("tone", tone);
        a.put("lastActiveAt", lastActive); a.put("profileId", id);
        return a;
    }

    private Map<String, Object> link(String id, String fromType, String fromName, String toName,
                                   int confidence, String method, boolean confirmed) {
        Map<String, Object> l = new LinkedHashMap<>();
        l.put("id", id); l.put("fromType", fromType); l.put("fromName", fromName);
        l.put("toName", toName == null ? "(服务账号)" : toName);
        l.put("confidence", confidence); l.put("method", method);
        l.put("boundAt", "2026-07-20T08:00:00Z"); l.put("confirmed", confirmed);
        return l;
    }

    private static String ownerFor(String host) {
        if (host == null) return "张三";
        if (host.contains("fin-01")) return "张三";
        if (host.contains("fin-02")) return "王五";
        if (host.contains("rd")) return "李四";
        return null;
    }

    private static String orgFor(String host) {
        if (host == null) return "安全部";
        if (host.contains("fin")) return "财务部";
        if (host.contains("rd")) return "研发部";
        if (host.contains("hr")) return "HR部";
        return "运营部";
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
    private static boolean contains(String hay, String needle) { return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase()); }
}

package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 接入组织页控制器（对接 apps/web-antd/src/api/dlp/org-access.ts，9 端点）。
 * 成员表（members）的"已绑定终端"列 = 真 AgentRegistry 中的 agent（host→部门/使用人映射），
 * 即"接入组织页接入的数据 = 真接入的设备 agent"。组织树/身份源为演示目录（identity directory 概念）。
 */
@RestController
@RequestMapping("/api/dlp/org-access")
public class OrgAccessController {

    private final AgentRegistry agentRegistry;

    public OrgAccessController(AgentRegistry agentRegistry) {
        this.agentRegistry = agentRegistry;
    }

    @GetMapping("/stats")
    public ApiResult<Map<String, Object>> stats() {
        List<AgentSummary> agents = agents();
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("totalMembers", agents.size());
        s.put("orgCount", 4);
        s.put("abnormalOrgCount", 0);
        s.put("userGroupCount", 2);
        s.put("lastSyncAt", "2026-07-15T08:00:00Z");
        return ApiResult.ok(s);
    }

    @GetMapping("/orgs")
    public ApiResult<Map<String, Object>> orgs(@RequestParam(required = false) String keyword) {
        List<Map<String, Object>> items = List.of(org(
                "qytangsase", "windows_ad", "Windows AD", "2026-07-15T08:00:00Z", "synced", true, agents().size()));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        r.put("total", items.size());
        return ApiResult.ok(r);
    }

    @GetMapping("/tree")
    public ApiResult<Map<String, Object>> tree(@RequestParam(required = false) String orgId) {
        // 组织树：按 agent 部门派生
        List<Map<String, Object>> roots = new ArrayList<>();
        Map<String, Object> root = node("root", "全组织", null, agents().size(), null);
        List<Map<String, Object>> children = new ArrayList<>();
        for (String dept : List.of("财务部", "研发部", "HR部", "法务部")) {
            long cnt = agents().stream().filter(a -> dept.equals(orgFor(a.host()))).count();
            children.add(node("dept-" + dept, dept, "root", (int) cnt, null));
        }
        root.put("children", children);
        roots.add(root);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", roots);
        r.put("total", 1 + children.size());
        return ApiResult.ok(r);
    }

    @GetMapping("/members")
    public ApiResult<Map<String, Object>> members(
            @RequestParam(required = false) String deptId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String accountStatus,
            @RequestParam(required = false) String bindStatus,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        List<AgentSummary> agents = agents();
        List<Map<String, Object>> items = new ArrayList<>();
        for (AgentSummary a : agents) {
            String dept = orgFor(a.host());
            String deptIdVal = "dept-" + dept;
            if (deptId != null && !deptId.isBlank() && !deptId.equals(deptIdVal)) continue;
            String user = userFor(a.host());
            if (keyword != null && !keyword.isBlank() && !user.contains(keyword) && !a.agentId().contains(keyword)) continue;
            if (accountStatus != null && !accountStatus.isBlank() && !accountStatus.equals("normal")) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.agentId());
            m.put("name", user);
            m.put("account", user);
            m.put("accountStatus", "normal");
            m.put("department", dept);
            m.put("boundTerminals", List.of(a.host()));
            m.put("role", "终端用户");
            if (bindStatus != null && !bindStatus.isBlank()) {
                boolean bound = "bound".equals(bindStatus);
                if (bound != !List.of(a.host()).isEmpty()) continue;
            }
            items.add(m);
        }
        long total = items.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? (int) total : Math.min(100, pageSize);
        List<Map<String, Object>> pageItems = items.stream().skip((long) (p - 1) * s).limit(s).toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", pageItems);
        r.put("total", total);
        r.put("page", p);
        r.put("pageSize", s);
        return ApiResult.ok(r);
    }

    @GetMapping("/source-options")
    public ApiResult<Map<String, Object>> sourceOptions() {
        List<Map<String, String>> items = List.of(
                src("windows_ad", "Windows AD"), src("dingtalk", "钉钉"), src("feishu", "飞书"),
                src("wecom", "企业微信"), src("ldap", "LDAP"), src("okta", "OKTA"),
                src("idaas", "IDAAS"), src("custom", "自定义"));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        return ApiResult.ok(r);
    }

    @PostMapping("/orgs")
    public ApiResult<Map<String, Object>> createOrg(@RequestBody Map<String, Object> payload) {
        Map<String, Object> o = org("custom-" + System.currentTimeMillis(),
                String.valueOf(payload.get("type")), String.valueOf(payload.get("name")),
                null, "pending", payload.get("autoSync") == Boolean.TRUE, 0);
        return ApiResult.ok(o);
    }

    @PutMapping("/orgs/{id}/auto-sync")
    public ApiResult<Map<String, Object>> updateAutoSync(@PathVariable String id, @RequestBody Map<String, Object> body) {
        return ApiResult.ok(org(id, "custom", id, "2026-07-15T08:00:00Z", "synced",
                Boolean.TRUE.equals(body.get("autoSync")), agents().size()));
    }

    @PostMapping("/orgs/{id}/sync")
    public ApiResult<Map<String, Object>> syncOrg(@PathVariable String id) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("syncStatus", "synced");
        r.put("message", "同步完成（" + agents().size() + " 个终端）");
        return ApiResult.ok(r);
    }

    @DeleteMapping("/orgs/{id}")
    public ApiResult<Map<String, Object>> deleteOrg(@PathVariable String id) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("deleted", true);
        return ApiResult.ok(r);
    }

    // ---- helpers ----

    private List<AgentSummary> agents() {
        String tenantId = currentTenant();
        return agentRegistry.list(tenantId);
    }

    private String currentTenant() {
        var ctx = TenantContextHolder.get();
        return ctx == null ? "t-default" : ctx.getTenantId();
    }

    private static Map<String, Object> org(String id, String type, String name, String lastSyncAt,
                                           String syncStatus, boolean autoSync, int memberCount) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("id", id);
        o.put("name", name);
        o.put("type", type);
        o.put("typeLabel", typeLabel(type));
        o.put("lastSyncAt", lastSyncAt);
        o.put("syncStatus", syncStatus);
        o.put("autoSync", autoSync);
        o.put("memberCount", memberCount);
        return o;
    }

    private static Map<String, Object> node(String id, String name, String parentId, int memberCount, List<Map<String, Object>> children) {
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("id", id);
        n.put("name", name);
        n.put("parentId", parentId);
        n.put("memberCount", memberCount);
        if (children != null) n.put("children", children);
        return n;
    }

    private static Map<String, String> src(String type, String label) {
        Map<String, String> s = new LinkedHashMap<>();
        s.put("type", type);
        s.put("label", label);
        return s;
    }

    private static String typeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "windows_ad" -> "Windows AD";
            case "dingtalk" -> "钉钉";
            case "feishu" -> "飞书";
            case "wecom" -> "企业微信";
            case "ldap" -> "LDAP";
            case "okta" -> "OKTA";
            case "idaas" -> "IDAAS";
            default -> "自定义";
        };
    }

    private static String orgFor(String host) {
        if (host == null) return "";
        if (host.contains("fin")) return "财务部";
        if (host.contains("rd")) return "研发部";
        if (host.contains("hr")) return "HR部";
        if (host.contains("legal")) return "法务部";
        return "运营部";
    }

    private static String userFor(String host) {
        if (host == null) return "";
        if (host.contains("fin-01")) return "张三";
        if (host.contains("fin-02")) return "赵六";
        if (host.contains("rd")) return "王五";
        if (host.contains("hr")) return "李四";
        if (host.contains("legal")) return "周七";
        return "admin";
    }
}

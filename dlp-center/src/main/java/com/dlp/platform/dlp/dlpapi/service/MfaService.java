package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MFA 管理前端服务（对接 apps/web-antd/src/api/dlp/user-mgmt-ext.ts 的 MFA/IP 白名单部分）。
 * 用户 MFA 状态、角色 MFA 策略、登录 IP 白名单，内存态种子数据。
 */
@Service
public class MfaService {

    private final TenantGuard guard;
    private final List<Map<String, Object>> users = new ArrayList<>();
    private final Map<String, Map<String, Object>> policies = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Object>> ipWhitelist = new ConcurrentHashMap<>();

    public MfaService(TenantGuard guard) {
        this.guard = guard;
        seed();
    }

    private void seed() {
        users.add(user("u-1", "admin", "admin@corp", "超级管理员", "r-super", "totp", "2026-01-01T00:00:00Z", "2026-07-25T08:00:00Z", "active", "运营部"));
        users.add(user("u-2", "zhangsan", "zhangsan@corp", "SOC 分析师", "r-analyst", "totp", "2026-02-01T00:00:00Z", "2026-07-25T07:00:00Z", "active", "安全部"));
        users.add(user("u-3", "lisi", "lisi@corp", "DLP 管理员", "r-admin", "sms", "2026-02-10T00:00:00Z", "2026-07-25T06:00:00Z", "active", "安全部"));
        users.add(user("u-4", "wangwu", "wangwu@corp", "审计员", "r-auditor", "none", null, null, "active", "合规部"));
        users.add(user("u-5", "zhaoliu", "zhaoliu@corp", "部门管理员", "r-dept", "totp", "2026-03-01T00:00:00Z", "2026-07-24T08:00:00Z", "inactive", "财务部"));

        policies.put("r-super", policy("r-super", "超级管理员", true, List.of("totp"), 1));
        policies.put("r-admin", policy("r-admin", "DLP 管理员", true, List.of("totp", "sms"), 1));
        policies.put("r-analyst", policy("r-analyst", "SOC 分析师", true, List.of("totp"), 1));
        policies.put("r-auditor", policy("r-auditor", "审计员", false, List.of(), 1));
        policies.put("r-dept", policy("r-dept", "部门管理员", false, List.of(), 1));

        ipWhitelist.put("ipw-1", ip("ipw-1", "10.0.0.0/8", "内网办公段", "admin", "2026-01-01T00:00:00Z"));
        ipWhitelist.put("ipw-2", ip("ipw-2", "203.0.113.10/32", "SOC 出口", "admin", "2026-02-01T00:00:00Z"));
    }

    public Map<String, Object> users(String keyword, String mfaType, String roleId, Integer page, Integer pageSize) {
        List<Map<String, Object>> filtered = users.stream()
                .filter(u -> keyword == null || keyword.isBlank()
                        || contains(str(u.get("username")), keyword) || contains(str(u.get("email")), keyword))
                .filter(u -> mfaType == null || mfaType.isBlank() || mfaType.equalsIgnoreCase(str(u.get("mfaType"))))
                .filter(u -> roleId == null || roleId.isBlank() || roleId.equals(u.get("roleId")))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Map<String, Object>> items = filtered.stream().skip((long) (p - 1) * s).limit(s).toList();
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totpCount", users.stream().filter(u -> "totp".equals(u.get("mfaType"))).count());
        stats.put("smsCount", users.stream().filter(u -> "sms".equals(u.get("mfaType"))).count());
        stats.put("noneCount", users.stream().filter(u -> "none".equals(u.get("mfaType"))).count());
        stats.put("enforcedRoleCount", policies.values().stream().filter(pol -> Boolean.TRUE.equals(pol.get("enforceMfa"))).count());
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items); r.put("total", total); r.put("page", p); r.put("pageSize", s); r.put("stats", stats);
        return r;
    }

    public Map<String, Object> reset(String userId) {
        for (Map<String, Object> u : users) {
            if (userId.equals(u.get("id"))) {
                u.put("mfaType", "none");
                u.put("boundAt", null);
                u.put("lastVerifiedAt", null);
                return Map.of("userId", userId, "username", str(u.get("username")), "message", "MFA 已重置，需用户重新绑定");
            }
        }
        return Map.of("userId", userId, "username", "", "message", "用户不存在");
    }

    public Map<String, Object> policies() {
        List<Map<String, Object>> items = new ArrayList<>(policies.values());
        return Map.of("items", items, "total", items.size());
    }

    public Map<String, Object> updatePolicy(String roleId, Map<String, Object> payload) {
        Map<String, Object> pol = policies.get(roleId);
        if (pol == null) pol = policy(roleId, roleId, false, List.of(), 0);
        if (payload != null) {
            if (payload.get("enforceMfa") != null) pol.put("enforceMfa", payload.get("enforceMfa"));
            if (payload.get("mfaTypes") instanceof List<?> l) pol.put("mfaTypes", l);
        }
        pol.put("updatedAt", Instant.now().toString());
        long affected = users.stream().filter(u -> roleId.equals(u.get("roleId"))).count();
        policies.put(roleId, pol);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("policy", pol);
        r.put("affectedUserCount", affected);
        r.put("message", "MFA 策略已更新");
        return r;
    }

    public Map<String, Object> listIpWhitelist(Integer page, Integer pageSize) {
        List<Map<String, Object>> items = new ArrayList<>(ipWhitelist.values());
        long total = items.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Map<String, Object>> pageItems = items.stream().skip((long) (p - 1) * s).limit(s).toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", pageItems); r.put("total", total); r.put("page", p); r.put("pageSize", s);
        return r;
    }

    public Map<String, Object> addIpWhitelist(Map<String, Object> payload) {
        String id = "ipw-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> e = ip(id, str(payload == null ? null : payload.get("cidr")),
                payload == null ? "" : str(payload.get("description")), "admin", Instant.now().toString());
        ipWhitelist.put(id, e);
        return e;
    }

    public Map<String, Object> deleteIpWhitelist(String id) {
        Map<String, Object> e = ipWhitelist.remove(id);
        String cidr = e == null ? "" : str(e.get("cidr"));
        return Map.of("id", id, "cidr", cidr, "deleted", e != null);
    }

    // ---- helpers ----
    private static Map<String, Object> user(String id, String username, String email, String role, String roleId,
                                           String mfaType, String boundAt, String lastVerified, String status, String dept) {
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("id", id); u.put("username", username); u.put("email", email);
        u.put("role", role); u.put("roleId", roleId); u.put("department", dept);
        u.put("mfaType", mfaType); u.put("boundAt", boundAt); u.put("lastVerifiedAt", lastVerified);
        u.put("status", status);
        return u;
    }

    private static Map<String, Object> policy(String roleId, String roleName, boolean enforce, List<String> types, int affected) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("roleId", roleId); p.put("roleName", roleName);
        p.put("enforceMfa", enforce); p.put("mfaTypes", types);
        p.put("affectedUserCount", affected); p.put("updatedAt", "2026-07-01T00:00:00Z");
        return p;
    }

    private static Map<String, Object> ip(String id, String cidr, String desc, String by, String createdAt) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("id", id); e.put("cidr", cidr); e.put("description", desc);
        e.put("createdAt", createdAt); e.put("createdBy", by);
        return e;
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
    private static boolean contains(String hay, String needle) { return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase()); }
}

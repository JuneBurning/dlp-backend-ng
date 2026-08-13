package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 受监控用户风险画像前端服务（对接 apps/web-antd/src/api/dlp/users.ts 的 getUserProfileList）。
 * 画像主体为代表性种子；alertCount 从真实 dlp_alerts 按用户聚合（real persistence 派生）。
 */
@Service
public class UserProfileService {

    private final AlertService alertService;
    private final TenantGuard guard;

    public UserProfileService(AlertService alertService, TenantGuard guard) {
        this.alertService = alertService;
        this.guard = guard;
    }

    public Map<String, Object> list(Integer page, Integer pageSize, String riskLevel,
                                    Boolean watchlisted, String keyword) {
        guard.currentTenantId();
        Map<String, Long> alertByUser = alertCountsByUser();
        List<Map<String, Object>> items = new ArrayList<>();
        items.add(profile("up-1", "u-2", "zhangsan", "张三", "安全部", 78, "high", "up", true, "2026-07-25T08:00:00Z", alertByUser.getOrDefault("zhangsan", 0L)));
        items.add(profile("up-2", "u-3", "lisi", "李四", "安全部", 92, "critical", "up", true, "2026-07-25T07:00:00Z", alertByUser.getOrDefault("lisi", 0L)));
        items.add(profile("up-3", "u-4", "wangwu", "王五", "合规部", 35, "medium", "stable", false, "2026-07-24T08:00:00Z", alertByUser.getOrDefault("wangwu", 0L)));
        items.add(profile("up-4", "u-5", "zhaoliu", "赵六", "财务部", 88, "high", "down", true, "2026-06-30T08:00:00Z", alertByUser.getOrDefault("zhaoliu", 0L)));
        items.add(profile("up-5", "ext-1", "zhouqi", "周七", "研发部", 95, "critical", "up", true, "2026-07-25T03:00:00Z", alertByUser.getOrDefault("zhouqi", 0L)));
        items.add(profile("up-6", "u-1", "admin", "管理员", "运营部", 12, "low", "stable", false, "2026-07-25T08:00:00Z", alertByUser.getOrDefault("admin", 0L)));

        List<Map<String, Object>> filtered = items.stream()
                .filter(p -> riskLevel == null || riskLevel.isBlank() || riskLevel.equals(p.get("riskLevel")))
                .filter(p -> watchlisted == null || watchlisted.equals(p.get("watchlisted")))
                .filter(p -> keyword == null || keyword.isBlank()
                        || contains(str(p.get("username")), keyword) || contains(str(p.get("fullName")), keyword))
                .sorted(Comparator.comparing(p -> (int) p.get("riskScore"), Comparator.reverseOrder()))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Map<String, Object>> pageItems = filtered.stream().skip((long) (p - 1) * s).limit(s).toList();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("critical", filtered.stream().filter(x -> "critical".equals(x.get("riskLevel"))).count());
        stats.put("high", filtered.stream().filter(x -> "high".equals(x.get("riskLevel"))).count());
        stats.put("watchlisted", filtered.stream().filter(x -> Boolean.TRUE.equals(x.get("watchlisted"))).count());
        stats.put("newAnomalies", 23);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", pageItems);
        r.put("total", total);
        r.put("stats", stats);
        return r;
    }

    private Map<String, Long> alertCountsByUser() {
        Map<String, Long> m = new LinkedHashMap<>();
        for (var a : alertService.allForTenant()) {
            String u = a.getUserAccount();
            if (u == null || u.isBlank()) continue;
            m.merge(u, 1L, Long::sum);
        }
        return m;
    }

    private Map<String, Object> profile(String id, String userId, String username, String fullName,
                                       String dept, int riskScore, String riskLevel, String trend,
                                       boolean watchlisted, String lastActivity, long alertCount) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", id); p.put("userId", userId); p.put("username", username);
        p.put("fullName", fullName); p.put("department", dept);
        p.put("riskScore", riskScore); p.put("riskLevel", riskLevel);
        p.put("riskTrend", trend); p.put("alertCount", alertCount);
        p.put("anomalyCount", Math.max(0, alertCount * 2));
        p.put("watchlisted", watchlisted);
        p.put("lastActivity", lastActivity);
        p.put("riskHistory", List.of(
                Map.of("date", "2026-07-19", "score", Math.max(0, riskScore - 10)),
                Map.of("date", "2026-07-22", "score", Math.max(0, riskScore - 5)),
                Map.of("date", "2026-07-25", "score", riskScore)));
        p.put("topAnomalies", List.of(
                Map.of("type", "off_hours_access", "count", 3, "lastTime", lastActivity),
                Map.of("type", "large_data_transfer", "count", 2, "lastTime", lastActivity)));
        Map<String, Object> baseline = new LinkedHashMap<>();
        baseline.put("avgDailyFiles", 120); baseline.put("avgDailyNetwork", 800);
        baseline.put("avgLoginHour", 9); baseline.put("avgSessionDuration", 480);
        p.put("baseline", baseline);
        Map<String, Object> current = new LinkedHashMap<>();
        current.put("avgDailyFiles", 180); current.put("avgDailyNetwork", 2400);
        current.put("avgLoginHour", 23); current.put("avgSessionDuration", 320);
        p.put("current", current);
        return p;
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
    private static boolean contains(String hay, String needle) { return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase()); }
}

package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SOAR 剧本库前端服务（对接 apps/web-antd/src/api/dlp/soar.ts 的 getPlaybooks）。
 * 引擎层（/api/soar trigger/execute/jobs）仍在 soar-service；本层为前端剧本库展示，
 * 落 dlp-center 合并运行时。剧本/节点/边为代表性种子数据。
 */
@Service
public class SoarPlaybookService {

    private final TenantGuard guard;

    public SoarPlaybookService(TenantGuard guard) {
        this.guard = guard;
    }

    public Map<String, Object> playbooks(String keyword, Boolean enabled) {
        guard.currentTenantId();
        List<Map<String, Object>> items = List.of(
                playbook("1", "数据泄露响应剧本", "严重告警触发后自动 AI 分析→封锁账户→通知", true, 128,
                        "2026-07-25T03:00:00Z",
                        nodes("严重告警触发", "trigger", "Charlotte AI 分析", "ai", "风险评分 > 80?", "condition", "封锁用户账户", "action", "发送告警通知", "action"),
                        edges("n1", "n2", "", "n2", "n3", "", "n3", "n4", "TRUE", "n3", "n5", "FALSE", "n4", "n5", "")),
                playbook("2", "Prompt 注入响应剧本", "AI 应用 Prompt 注入检测→拦截→审计→通知", true, 67,
                        "2026-07-24T09:00:00Z",
                        nodes("Prompt 注入检测", "trigger", "拦截请求", "action", "记录审计日志", "action", "通知安全团队", "action"),
                        edges("n1", "n2", "", "n2", "n3", "", "n3", "n4", "")),
                playbook("3", "USB 异常拷贝响应剧本", "USB 大文件拷贝→取证→隔离主机→工单", false, 12,
                        "2026-07-20T10:00:00Z",
                        nodes("USB 拷贝告警", "trigger", "采集取证", "action", "隔离主机", "action", "创建工单", "action"),
                        edges("n1", "n2", "", "n2", "n3", "", "n3", "n4", "")),
                playbook("4", "暴力破解响应剧本", "SSH 暴力破解→封禁 IP→通知", true, 45,
                        "2026-07-22T14:00:00Z",
                        nodes("暴力破解检测", "trigger", "封禁来源 IP", "action", "通知安全团队", "action"),
                        edges("n1", "n2", "", "n2", "n3", "")));
        List<Map<String, Object>> filtered = items.stream()
                .filter(p -> keyword == null || keyword.isBlank() || contains(str(p.get("name")) + str(p.get("description")), keyword))
                .filter(p -> enabled == null || enabled.equals(p.get("enabled")))
                .toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", filtered);
        return r;
    }

    // ---- helpers ----
    private static Map<String, Object> playbook(String id, String name, String desc, boolean enabled,
                                                int triggerCount, String lastRun,
                                                List<Map<String, Object>> nodes, List<Map<String, Object>> edges) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", id); p.put("name", name); p.put("description", desc);
        p.put("enabled", enabled); p.put("nodes", nodes); p.put("edges", edges);
        p.put("triggerCount", triggerCount); p.put("lastRun", lastRun);
        return p;
    }

    private static List<Map<String, Object>> nodes(String... titles) {
        List<Map<String, Object>> r = new java.util.ArrayList<>();
        String[] types = {"trigger", "ai", "condition", "action", "action"};
        int[] x = {60, 240, 420, 600, 780};
        int[] y = {120, 120, 120, 120, 120};
        for (int i = 0; i < titles.length; i++) {
            Map<String, Object> n = new LinkedHashMap<>();
            n.put("id", "n" + (i + 1));
            n.put("type", types[Math.min(i, types.length - 1)]);
            n.put("title", titles[i]);
            n.put("x", x[Math.min(i, x.length - 1)]);
            n.put("y", y[Math.min(i, y.length - 1)]);
            r.add(n);
        }
        return r;
    }

    private static List<Map<String, Object>> edges(String... kv) {
        List<Map<String, Object>> r = new java.util.ArrayList<>();
        for (int i = 0; i + 2 < kv.length; i += 3) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("id", "e" + (i / 3 + 1));
            e.put("source", kv[i]);
            e.put("target", kv[i + 1]);
            e.put("label", kv[i + 2]);
            r.add(e);
        }
        return r;
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
    private static boolean contains(String hay, String needle) { return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase()); }
}

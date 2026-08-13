package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * NIDS（网络入侵检测）前端服务（对接 apps/web-antd/src/api/dlp/nids.ts）。
 * 传感器/告警/会话/规则集/策略为代表性种子数据（网络面，无 agent 派生）。
 */
@Service
public class NidsService {

    private final TenantGuard guard;

    public NidsService(TenantGuard guard) {
        this.guard = guard;
    }

    public Map<String, Object> bootstrap() {
        guard.currentTenantId();
        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("sensors", 4);
        overview.put("throughput", "1.2 Gbps");
        overview.put("packetLoss", "0.02%");
        overview.put("detections24h", 187);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("overview", overview);
        r.put("sensors", sensors());
        r.put("alerts", alerts());
        r.put("sessions", sessions());
        r.put("rulePacks", rulePacks());
        r.put("ruleSets", ruleSets());
        r.put("policyPack", policyPack());
        return r;
    }

    public Map<String, Object> detail(String id) {
        List<Map<String, Object>> all = alerts();
        Map<String, Object> alert = all.get(0);
        for (Map<String, Object> a : all) if (a.get("id").equals(id)) alert = a;
        Map<String, Object> traffic = new LinkedHashMap<>();
        traffic.put("segment", "DMZ");
        traffic.put("application", "HTTPS");
        traffic.put("destinationRisk", "high");
        traffic.put("sensorPath", "core-switch-mirror");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("alert", alert);
        r.put("trafficProfile", traffic);
        r.put("evidenceBlocks", List.of(
                Map.of("title", "数据包", "items", List.of("203.0.113.10:443 → 10.0.0.5:51234", "SYN+ACK")),
                Map.of("title", "载荷", "items", List.of("TLS SNI: evil.example.com", "JA3: 17b3...")),
                Map.of("title", "情报", "items", List.of("203.0.113.10 命中威胁情报"))));
        r.put("timeline", List.of(
                Map.of("time", "2026-07-25T03:00:00Z", "title", "检测", "detail", "命中 C2 通信规则", "type", "detection"),
                Map.of("time", "2026-07-25T03:01:00Z", "title", "响应", "detail", "联动阻断", "type", "response"),
                Map.of("time", "2026-07-25T03:02:00Z", "title", "情报", "detail", "情报源更新", "type", "intel")));
        r.put("responsePlan", List.of(
                Map.of("title", "阻断外联", "owner", "王五", "status", "进行中", "actions", List.of("下发 ACL", "通知 SOC")),
                Map.of("title", "溯源", "owner", "王五", "status", "待处理", "actions", List.of("情报关联", "样本采集"))));
        r.put("related", List.of(
                Map.of("label", "关联主机", "value", "rd-02.corp", "route", "/dlp/hids"),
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
        Map<String, Object> p = defaultPolicy("nids-" + id + "-clone", name == null ? "克隆策略" : name);
        p.put("status", "draft");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("policy", p);
        r.put("message", "策略已克隆");
        return r;
    }

    public Map<String, Object> action(String action, String target, String type) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("message", switch (action == null ? "" : action) {
            case "block" -> "已下发阻断：" + (target == null ? "" : target);
            case "pcap", "capture" -> "已开始抓包：" + (target == null ? "" : target);
            case "deploy" -> "策略已下发：" + (target == null ? "" : target);
            case "replay" -> "回放用例已启动：" + (type == null ? "" : type);
            default -> "已执行：" + action;
        });
        return r;
    }

    // ---- seed ----

    private List<Map<String, Object>> sensors() {
        return List.of(
                sensor("ns-1", "DMZ 传感器", "DMZ", "mirror", "620 Mbps", "0.01%", "healthy", List.of("HTTP", "HTTPS", "DNS"), "full"),
                sensor("ns-2", "内网传感器-1", "内网", "mirror", "480 Mbps", "0.02%", "healthy", List.of("SMB", "RDP"), "full"),
                sensor("ns-3", "内网传感器-2", "内网", "mirror", "350 Mbps", "0.05%", "degraded", List.of("Kerberos"), "full"),
                sensor("ns-4", "出口传感器", "出口", "mirror", "800 Mbps", "0.00%", "healthy", List.of("HTTPS", "TLS"), "full"));
    }

    private Map<String, Object> sensor(String id, String name, String zone, String mode, String throughput, String loss, String status, List<String> protocols, String depth) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("id", id); s.put("name", name); s.put("zone", zone); s.put("mode", mode);
        s.put("throughput", throughput); s.put("packetLoss", loss); s.put("status", status);
        s.put("protocols", protocols); s.put("inspectionDepth", depth);
        return s;
    }

    private List<Map<String, Object>> alerts() {
        return List.of(
                alert("na-1", "C2 通信", "critical", "HTTPS", "203.0.113.10:443", "10.0.0.5:51234", "ETPRO C2", "0.95", "command_and_control", "T1071", List.of("JA3 异常", "SNI: evil"), "blocked", "rd-02.corp", "ic-5", "nids-p2", "2026-07-25T03:00:00Z"),
                alert("na-2", "暴力破解 SSH", "high", "SSH", "5.6.7.8:22", "10.0.0.6:51000", "SSH brute force", "0.85", "credential_access", "T1110", List.of("5 次失败", "来源IP异常"), "alert", null, null, "nids-p1", "2026-07-25T02:30:00Z"),
                alert("na-3", "DNS 隧道", "high", "DNS", "10.0.0.5:53", "8.8.8.8:53", "DNS tunneling", "0.80", "exfiltration", "T1048", List.of("TXT 查询异常", "高熵子域"), "alert", null, null, "nids-p2", "2026-07-25T01:00:00Z"),
                alert("na-4", "横向扫描", "medium", "TCP", "10.0.0.5", "10.0.0.0/24", "Port scan", "0.70", "discovery", "T1046", List.of("扫描 1000 端口"), "alert", null, null, "nids-p1", "2026-07-24T23:00:00Z"));
    }

    private Map<String, Object> alert(String id, String title, String sev, String proto, String src, String dst, String detection, String conf, String tactic, String technique, List<String> evidence, String action, String host, String incident, String policyId, String time) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("id", id); a.put("title", title); a.put("severity", sev); a.put("protocol", proto);
        a.put("source", src); a.put("destination", dst); a.put("detection", detection);
        a.put("confidence", conf); a.put("tactic", tactic); a.put("evidence", evidence);
        a.put("action", action); a.put("linkedHost", host); a.put("linkedIncidentId", incident);
        a.put("linkedPolicyId", policyId); a.put("occurredAt", time);
        return a;
    }

    private List<Map<String, Object>> sessions() {
        return List.of(
                Map.of("id", "se-1", "proto", "HTTPS", "source", "10.0.0.5:51234", "destination", "203.0.113.10:443", "bytes", "1.2MB", "tls", "TLS1.3", "anomaly", "C2 SNI"),
                Map.of("id", "se-2", "proto", "DNS", "source", "10.0.0.5:53", "destination", "8.8.8.8:53", "bytes", "48KB", "tls", "-", "anomaly", "隧道"),
                Map.of("id", "se-3", "proto", "SSH", "source", "5.6.7.8:22", "destination", "10.0.0.6:51000", "bytes", "320KB", "tls", "-", "anomaly", "暴力破解"));
    }

    private List<Map<String, Object>> rulePacks() {
        return List.of(
                Map.of("id", "rp-1", "name", "ET Open", "type", "社区", "version", "2026.07.25", "hits24h", 120, "status", "active"),
                Map.of("id", "rp-2", "name", "ETPRO", "type", "商业", "version", "2026.07.25", "hits24h", 67, "status", "active"),
                Map.of("id", "rp-3", "name", "本地规则", "type", "本地", "version", "1.0", "hits24h", 5, "status", "active"));
    }

    private List<Map<String, Object>> ruleSets() {
        Map<String, Object> rs = new LinkedHashMap<>();
        rs.put("id", "rs-1"); rs.put("name", "DMZ 默认规则集"); rs.put("engine", "suricata");
        rs.put("description", "DMZ 区域默认检测规则集"); rs.put("status", "published"); rs.put("version", "1.2");
        rs.put("createdAt", "2026-06-01T08:00:00Z"); rs.put("updatedAt", "2026-07-20T08:00:00Z");
        rs.put("totalSources", 3); rs.put("totalRules", 45200); rs.put("mode", "ids");
        rs.put("deploymentScope", "DMZ");
        rs.put("sources", List.of(
                Map.of("id", "src-1", "name", "ET Open", "branch", "main",
                        "categories", List.of(Map.of("name", "c2", "description", "C2 通信", "createdAt", "2026-06-01T08:00:00Z", "ruleCount", 1200),
                                Map.of("name", "exploit", "description", "漏洞利用", "createdAt", "2026-06-01T08:00:00Z", "ruleCount", 8900)),
                        "disabledRules", List.of(Map.of("sid", "2000001", "message", "旧规则", "reason", "误报")))));
        rs.put("localOverrides", List.of(
                Map.of("sid", "9000001", "action", "drop", "message", "本地阻断", "category", "c2", "sourceName", "本地", "state", "active")));
        rs.put("activity", List.of(
                Map.of("sid", "2100001", "message", "ET C2", "category", "c2", "hits", 23, "action", "drop", "sourceName", "ETPRO"),
                Map.of("sid", "2100002", "message", "SSH brute", "category", "brute", "hits", 45, "action", "alert", "sourceName", "ET Open")));
        return List.of(rs);
    }

    private Map<String, Object> policyPack() {
        Map<String, Object> pack = new LinkedHashMap<>();
        pack.put("designPrinciples", List.of("默认告警+关键阻断", "情报驱动", "误报收敛"));
        pack.put("policies", List.of(
                defaultPolicy("nids-p1", "标准网络检测策略"),
                defaultPolicy("nids-p2", "DMZ 严格策略"),
                defaultPolicy("nids-p3", "出口检测策略")));
        return pack;
    }

    private Map<String, Object> defaultPolicy(String id, String name) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", id); p.put("name", name); p.put("status", "published"); p.put("version", "1.0");
        p.put("lastPublishedAt", "2026-07-15T08:00:00Z");
        p.put("mode", "ids"); p.put("deploymentScope", "DMZ"); p.put("segmentScope", "dmz-seg");
        p.put("ruleSetId", "rs-1"); p.put("defaultAction", "alert");
        p.put("inspectionProfile", "full"); p.put("parserCoverage", List.of("HTTP", "DNS", "TLS", "SSH"));
        p.put("tlsAnalytics", List.of("JA3", "SNI")); p.put("dnsHeuristics", List.of("隧道检测", "DGA"));
        p.put("thresholding", List.of("同源 5/60s"));
        p.put("pcapRetention", "30天");
        p.put("responsePlaybook", "pb-nids-1"); p.put("responseStrategy", "自动阻断 C2");
        p.put("suppressions", List.of(Map.of("id", "sup-1", "name", "已知扫描器", "condition", "src_ip=10.0.0.1", "expiresAt", "2026-08-01T00:00:00Z")));
        p.put("intelFeeds", List.of(
                Map.of("name", "威胁情报-IP", "status", "active", "coverage", "98%", "lastSync", "2026-07-25T06:00:00Z")));
        p.put("replayCases", List.of(
                Map.of("id", "rp-1", "name", "C2 回放", "result", "pass", "detail", "正确阻断"),
                Map.of("id", "rp-2", "name", "误报回放", "result", "observe", "detail", "需观察")));
        return p;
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

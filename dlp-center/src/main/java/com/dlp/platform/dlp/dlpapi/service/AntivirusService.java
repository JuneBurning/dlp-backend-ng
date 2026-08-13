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
 * 杀毒（终端防护）前端服务（对接 apps/web-antd/src/api/dlp/antivirus.ts）。
 * 终端/主机从真实 AgentRegistry 派生；威胁/扫描任务/策略/特征库等为代表性种子数据。
 * 产品展示面，无专属持久化存储——与 XdrFrontendService 同属"对接前端"薄服务。
 */
@Service
public class AntivirusService {

    private final AgentRegistry agentRegistry;
    private final TenantGuard guard;

    public AntivirusService(AgentRegistry agentRegistry, TenantGuard guard) {
        this.agentRegistry = agentRegistry;
        this.guard = guard;
    }

    public Map<String, Object> bootstrap() {
        String tenantId = guard.currentTenantId();
        List<AgentSummary> agents = agentRegistry.list(tenantId);
        List<Map<String, Object>> endpoints = new ArrayList<>();
        int i = 0;
        for (AgentSummary a : agents) {
            endpoints.add(endpoint(a, i++));
        }
        if (endpoints.isEmpty()) {
            endpoints.add(endpoint(null, 0));
        }

        Map<String, Object> stats = new LinkedHashMap<>();
        int total = endpoints.size();
        long protectedCnt = endpoints.stream().filter(e -> "protected".equals(e.get("status"))).count();
        stats.put("total", total);
        stats.put("protected", protectedCnt);
        stats.put("threat", 1);
        stats.put("offline", endpoints.stream().filter(e -> "offline".equals(e.get("status"))).count());
        stats.put("outdated", 1);
        stats.put("scanning", 1);
        stats.put("isolated", 0);
        stats.put("protectionRate", total == 0 ? 100 : Math.round(protectedCnt * 10000.0 / total) / 100.0);
        stats.put("threatsBlocked24h", 23);
        stats.put("quarantined", 5);
        stats.put("signatureVersion", "2026.07.25.001");
        stats.put("lastSignatureUpdate", "2026-07-25T08:00:00Z");

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("stats", stats);
        r.put("endpoints", endpoints);
        r.put("threats", threats());
        r.put("scanTasks", scanTasks());
        r.put("scanHistory", scanHistory());
        r.put("trend", trend());
        r.put("policies", policies());
        r.put("signatureDB", signatureDB());
        r.put("detectionRules", detectionRules());
        r.put("quarantine", quarantine());
        return r;
    }

    public Map<String, Object> action(String action, String target, String scanType, List<String> ids) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("message", switch (action == null ? "" : action) {
            case "scan" -> "已下发扫描任务（" + (scanType == null ? "quick" : scanType) + "）";
            case "isolate", "isolate_host" -> "已隔离终端：" + (target == null ? String.join(",", ids == null ? List.of() : ids) : target);
            case "release", "release_host" -> "已解除隔离：" + (target == null ? "" : target);
            case "update_signature", "update" -> "已下发特征库更新";
            case "quarantine" -> "已隔离威胁文件：" + String.join(",", ids == null ? List.of() : ids);
            case "restore" -> "已恢复隔离文件：" + String.join(",", ids == null ? List.of() : ids);
            case "delete" -> "已删除隔离文件：" + String.join(",", ids == null ? List.of() : ids);
            default -> "已执行动作：" + action;
        });
        return r;
    }

    public Map<String, Object> savePolicy(Map<String, Object> policy) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("message", "策略已保存（草稿）");
        r.put("policy", policy == null ? Map.of() : policy);
        return r;
    }

    public Map<String, Object> publishPolicy(Map<String, Object> policy) {
        Map<String, Object> p = policy == null ? new LinkedHashMap<>() : new LinkedHashMap<>(policy);
        p.put("status", "published");
        p.put("version", bumpVersion(String.valueOf(p.getOrDefault("version", "1.0"))));
        p.put("lastPublishedAt", "2026-07-25T08:00:00Z");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("message", "策略已发布");
        r.put("policy", p);
        return r;
    }

    // ---- seed builders ----

    private Map<String, Object> endpoint(AgentSummary a, int idx) {
        Map<String, Object> e = new LinkedHashMap<>();
        String host = a == null ? "host-01" : a.host();
        e.put("id", a == null ? "ep-1" : a.agentId());
        e.put("hostname", host);
        e.put("user", userFor(host));
        e.put("dept", deptFor(host));
        e.put("ip", "10.0." + (idx + 1) + "." + (idx + 10));
        e.put("os", a == null ? "Windows 11" : (a.platform() == null ? "Windows 11" : a.platform()));
        e.put("group", "默认终端组");
        e.put("agentVersion", a == null ? "3.2.1" : (a.version() == null ? "3.2.1" : a.version()));
        e.put("engineVersion", "5.4.2");
        e.put("signatureVersion", "2026.07.25.001");
        e.put("status", a != null && "offline".equalsIgnoreCase(a.status()) ? "offline" : statusFor(idx));
        e.put("lastScan", "2026-07-25T06:00:00Z");
        e.put("threats", idx == 1 ? 2 : 0);
        e.put("signatureDate", "2026-07-25T08:00:00Z");
        e.put("uptime", idx + 1 + "d 3h");
        e.put("cpu", 10 + idx * 5);
        e.put("mem", 40 + idx * 8);
        e.put("risk", idx == 1 ? "high" : "low");
        e.put("realtimeProtection", true);
        e.put("isolated", false);
        e.put("policyName", "标准防护策略");
        return e;
    }

    private List<Map<String, Object>> threats() {
        return List.of(
                threat("av-t1", "fin-01.corp", "张三", "/tmp/恶意.exe", "Trojan.Generic", "木马", "critical", "blocked", "signature", "2026-07-25T08:10:00Z", "sha256:t1", "1.2MB", "ar-av1", "T1203"),
                threat("av-t2", "rd-01.corp", "李四", "/下载/doc.exe", "Adware.Bundle", "广告软件", "medium", "quarantined", "heuristic", "2026-07-25T09:00:00Z", "sha256:t2", "800KB", "ar-av2", "T1027"),
                threat("av-t3", "fin-02.corp", "王五", "/temp/crypt.dll", "Ransomware.Locky", "勒索软件", "critical", "blocked", "ml", "2026-07-24T22:00:00Z", "sha256:t3", "2.1MB", "ar-av3", "T1486"));
    }

    private Map<String, Object> threat(String id, String host, String user, String file, String name, String cat,
                                      String sev, String action, String engine, String time, String sha, String size, String ruleId, String mitre) {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("id", id); t.put("hostname", host); t.put("user", user); t.put("file", file);
        t.put("threatName", name); t.put("category", cat); t.put("severity", sev);
        t.put("action", action); t.put("engine", engine); t.put("time", time);
        t.put("sha256", sha); t.put("size", size); t.put("ruleId", ruleId); t.put("mitre", mitre);
        return t;
    }

    private List<Map<String, Object>> scanTasks() {
        return List.of(
                scanTask("av-s1", "财务部快速扫描", "quick", "财务部全部终端", "running", 65, 3200, 5000, 1, "2026-07-25T10:00:00Z", "10m", 4, "0 8 * * 1-5", "张三"),
                scanTask("av-s2", "全量深度扫描", "full", "全部终端", "scheduled", 0, 0, 12000, 0, null, null, 12, "0 2 * * 0", "admin"),
                scanTask("av-s3", "U盘 removable 扫描", "removable", "研发部", "completed", 100, 8, 8, 0, "2026-07-24T14:00:00Z", null, 6, "手动", "李四"));
    }

    private Map<String, Object> scanTask(String id, String name, String type, String target, String status,
                                        int progress, int scanned, int total, int threats, String start, String eta, int endpoints, String schedule, String by) {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("id", id); t.put("name", name); t.put("type", type); t.put("target", target);
        t.put("status", status); t.put("progress", progress); t.put("scannedFiles", scanned);
        t.put("totalFiles", total); t.put("threatsFound", threats); t.put("startTime", start);
        t.put("eta", eta); t.put("endpoints", endpoints); t.put("schedule", schedule); t.put("triggeredBy", by);
        return t;
    }

    private List<Map<String, Object>> scanHistory() {
        return List.of(
                hist("av-h1", "fin-01.corp", "quick", "clean", "2m", 1200, 0, "2026-07-24T08:00:00Z"),
                hist("av-h2", "rd-01.corp", "full", "threat", "15m", 8000, 1, "2026-07-23T02:00:00Z"),
                hist("av-h3", "fin-02.corp", "removable", "clean", "1m", 8, 0, "2026-07-24T14:00:00Z"));
    }

    private Map<String, Object> hist(String id, String host, String type, String result, String dur, int files, int threats, String time) {
        Map<String, Object> h = new LinkedHashMap<>();
        h.put("id", id); h.put("hostname", host); h.put("type", type); h.put("result", result);
        h.put("duration", dur); h.put("files", files); h.put("threats", threats); h.put("time", time);
        return h;
    }

    private List<Map<String, Object>> trend() {
        return List.of(
                trend("2026-07-19", 3, 12, 2), trend("2026-07-20", 1, 10, 1), trend("2026-07-21", 0, 8, 0),
                trend("2026-07-22", 5, 15, 4), trend("2026-07-23", 2, 11, 2), trend("2026-07-24", 1, 9, 1),
                trend("2026-07-25", 3, 6, 3));
    }

    private Map<String, Object> trend(String date, int threats, int scans, int blocked) {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("date", date); t.put("threats", threats); t.put("scans", scans); t.put("blocked", blocked);
        return t;
    }

    private List<Map<String, Object>> policies() {
        return List.of(defaultPolicy("av-p1", "标准防护策略", true), defaultPolicy("av-p2", "研发部严格策略", false));
    }

    private Map<String, Object> defaultPolicy(String id, String name, boolean isDefault) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", id); p.put("name", name); p.put("status", "published");
        p.put("version", "1.2"); p.put("lastPublishedAt", "2026-07-20T08:00:00Z");
        p.put("scope", isDefault ? "全部终端" : "研发部"); p.put("appliedEndpoints", isDefault ? 12 : 6);
        p.put("isDefault", isDefault);
        p.put("realtimeProtection", Map.of("enabled", true, "fileMonitor", true, "webProtection", true,
                "emailProtection", true, "usbScan", true, "downloadScan", true, "scanArchives", true, "maxArchiveSizeMb", 256));
        p.put("scheduledScan", Map.of("enabled", true, "scanType", "full", "frequency", "weekly",
                "time", "02:00", "cpuLimitPercent", 50, "scanOnIdleOnly", false, "wakeToScan", true, "skipOnBattery", true));
        p.put("threatHandling", Map.of("defaultAction", "quarantine", "autoQuarantine", true,
                "quarantineRetentionDays", 30, "submitSamples", true, "notifyUser", true));
        p.put("advancedDetection", Map.of("heuristic", true, "heuristicLevel", "balanced",
                "cloudLookup", true, "machineLearning", true, "behaviorAnalysis", true,
                "ransomwareShield", true, "exploitGuard", true, "usbDeviceControl", true, "potentiallyUnwanted", true));
        p.put("exclusions", Map.of("paths", List.of("/opt/exclude"), "extensions", List.of(".tmp"),
                "processes", List.of("agent.exe")));
        return p;
    }

    private Map<String, Object> signatureDB() {
        Map<String, Object> db = new LinkedHashMap<>();
        db.put("version", "2026.07.25.001"); db.put("releaseDate", "2026-07-25T08:00:00Z");
        db.put("totalSignatures", 1284567); db.put("scanEngineVersion", "5.4.2");
        db.put("updateChannel", "cloud"); db.put("autoUpdate", true); db.put("nextUpdate", "2026-07-26T08:00:00Z");
        db.put("coveragePercent", 98.5);
        db.put("modules", List.of(
                Map.of("key", "main", "name", "主特征库", "version", "2026.07.25.001", "count", 1200000, "updatedAt", "2026-07-25T08:00:00Z", "status", "current"),
                Map.of("key", "heur", "name", "启发式规则", "version", "3.1", "count", 54000, "updatedAt", "2026-07-24T08:00:00Z", "status", "current"),
                Map.of("key", "ml", "name", "ML 模型", "version", "2.0", "count", 1, "updatedAt", "2026-07-20T08:00:00Z", "status", "current"),
                Map.of("key", "cloud", "name", "云查询", "version", "live", "count", 0, "updatedAt", "2026-07-25T08:00:00Z", "status", "current"),
                Map.of("key", "ransom", "name", "勒索防护", "version", "1.5", "count", 30567, "updatedAt", "2026-07-23T08:00:00Z", "status", "outdated")));
        return db;
    }

    private List<Map<String, Object>> detectionRules() {
        return List.of(
                rule("av-r1", "Trojan.Generic 检测", "trojan", "木马", "critical", "signature", 1200, "windows", "enabled", "blocked", "T1203"),
                rule("av-r2", "勒索软件行为", "ransomware", "勒索", "critical", "behavior", 340, "windows", "enabled", "blocked", "T1486"),
                rule("av-r3", "广告软件", "adware", "广告", "medium", "heuristic", 560, "windows", "enabled", "quarantined", "T1027"),
                rule("av-r4", "可疑 PowerShell", "script", "脚本", "high", "ml", 12, "windows", "disabled", "blocked", "T1059"));
    }

    private Map<String, Object> rule(String id, String name, String family, String cat, String sev,
                                    String engine, int sig, String platform, String status, String action, String mitre) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id); r.put("name", name); r.put("family", family); r.put("category", cat);
        r.put("severity", sev); r.put("engine", engine); r.put("signatures", sig);
        r.put("platform", platform); r.put("status", status); r.put("action", action);
        r.put("updatedAt", "2026-07-24T08:00:00Z"); r.put("mitre", mitre); r.put("detections30d", sig / 10);
        r.put("description", name + " 检测规则");
        return r;
    }

    private List<Map<String, Object>> quarantine() {
        return List.of(
                qitem("av-q1", "rd-01.corp", "/下载/doc.exe", "Adware.Bundle", "广告软件", "800KB", "2026-07-25T09:00:00Z", "sha256:t2", "/下载/doc.exe", "quarantined", "2026-08-25T09:00:00Z"),
                qitem("av-q2", "fin-02.corp", "/temp/crypt.dll", "Ransomware.Locky", "勒索软件", "2.1MB", "2026-07-24T22:00:00Z", "sha256:t3", "/temp/crypt.dll", "deleted", null));
    }

    private Map<String, Object> qitem(String id, String host, String file, String name, String cat, String size,
                                     String time, String sha, String path, String status, String autoDelete) {
        Map<String, Object> q = new LinkedHashMap<>();
        q.put("id", id); q.put("hostname", host); q.put("file", file); q.put("threatName", name);
        q.put("category", cat); q.put("size", size); q.put("quarantineTime", time); q.put("sha256", sha);
        q.put("originalPath", path); q.put("status", status); q.put("autoDeleteAt", autoDelete);
        return q;
    }

    private static String statusFor(int idx) {
        return switch (idx % 5) {
            case 0 -> "protected";
            case 1 -> "threat";
            case 2 -> "scanning";
            case 3 -> "outdated";
            default -> "protected";
        };
    }

    private static String userFor(String host) {
        if (host == null) return "admin";
        if (host.contains("fin-01")) return "张三";
        if (host.contains("rd")) return "李四";
        if (host.contains("fin-02")) return "王五";
        if (host.contains("hr")) return "李四";
        return "admin";
    }

    private static String deptFor(String host) {
        if (host == null) return "运营部";
        if (host.contains("fin")) return "财务部";
        if (host.contains("rd")) return "研发部";
        if (host.contains("hr")) return "HR部";
        return "运营部";
    }

    private static String bumpVersion(String v) {
        if (v == null || v.isBlank()) return "1.0";
        String[] parts = v.split("\\.");
        if (parts.length < 2) return v + ".1";
        try {
            int minor = Integer.parseInt(parts[parts.length - 1]);
            parts[parts.length - 1] = String.valueOf(minor + 1);
            return String.join(".", parts);
        } catch (NumberFormatException ex) {
            return v + ".1";
        }
    }
}

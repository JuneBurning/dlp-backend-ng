package com.dlp.platform.xdr.xdrapi.service;

import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.xdr.xdrapi.repository.XdrDataEntity;
import com.dlp.platform.xdr.xdrapi.repository.XdrDataRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * XDR 前端契约服务（18 个 /api/dlp/xdr/* 端点，全部 GET，返回 Map 形状对齐 xdr-alert-center.ts）。
 * 数据源：xdr_data 表（item 类多行 / blob 类单行）。中间件：AlertStore/EventBus/GraphStore 由
 * XdrDataSeeder 装载；本服务读 TimeSeriesStore（狩猎指标趋势，ClickHouse 抽象）。
 */
@Service
public class XdrFrontendService {

    private static final Set<String> SEVERITIES = Set.of("critical", "high", "medium", "low");

    private final XdrDataRepository repo;
    private final ObjectMapper mapper;
    private final TenantGuard guard;
    private final TimeSeriesStore timeSeriesStore;

    public XdrFrontendService(XdrDataRepository repo, ObjectMapper mapper, TenantGuard guard,
                              TimeSeriesStore timeSeriesStore) {
        this.repo = repo;
        this.mapper = mapper;
        this.guard = guard;
        this.timeSeriesStore = timeSeriesStore;
    }

    private String tenant() {
        return guard.currentTenantId();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parse(String payload) {
        try {
            return mapper.readValue(payload, Map.class);
        } catch (Exception e) {
            throw new IllegalStateException("解析 XDR payload 失败: " + e.getMessage(), e);
        }
    }

    private List<Map<String, Object>> items(String kind) {
        return repo.findByTenantIdAndKindOrderBySeqAsc(tenant(), kind).stream()
                .map(XdrDataEntity::getPayload).map(this::parse).toList();
    }

    private Map<String, Object> blob(String kind) {
        return repo.findFirstByTenantIdAndKind(tenant(), kind)
                .map(XdrDataEntity::getPayload).map(this::parse)
                .orElseThrow(() -> new com.dlp.platform.common.exception.PlatformException(
                        com.dlp.platform.common.api.ErrorCode.NOT_FOUND,
                        "XDR 数据不存在: kind=" + kind + " tenant=" + tenant()));
    }

    private static String s(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? "" : v.toString();
    }

    private static boolean eq(Map<String, Object> m, String k, String expected) {
        return expected == null || expected.isEmpty() || expected.equals(s(m, k));
    }

    // ── 告警中心 ─────────────────────────────────────────────────
    public Map<String, Object> realtime(Map<String, Object> q) {
        List<Map<String, Object>> all = items("realtime");
        String keyword = str(q, "keyword"), severity = str(q, "severity"),
                source = str(q, "source"), status = str(q, "status"),
                field = str(q, "field"), fieldValue = str(q, "fieldValue");
        String sort = str(q, "sort"); // newest|oldest
        int page = intOr(q, "page", 1), size = intOr(q, "pageSize", 20);

        List<Map<String, Object>> filtered = all.stream().filter(m ->
                (keyword.isEmpty() || containsAny(m, keyword, "title", "summary", "host", "ip", "process"))
                        && eq(m, "severity", severity) && eq(m, "source", source) && eq(m, "status", status)
                        && (field.isEmpty() || fieldValue.isEmpty() || fieldValue.equals(s(m, field))))
                .collect(Collectors.toList());
        filtered.sort(byTime(sort));

        long total = filtered.size();
        PageRequest pr = PageRequest.of(page, size);
        pr.assertWithin(total);
        int from = (int) pr.offset();
        int to = Math.min(from + size, filtered.size());
        List<Map<String, Object>> pageItems = from >= filtered.size() ? List.of() : new ArrayList<>(filtered.subList(from, to));

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("critical", countSeverity(filtered, "critical"));
        stats.put("high", countSeverity(filtered, "high"));
        stats.put("medium", countSeverity(filtered, "medium"));
        stats.put("low", countSeverity(filtered, "low"));
        stats.put("lastHour", (int) filtered.stream().filter(m -> s(m, "time").compareTo("2026-07-12 09:30:00") > 0).count());
        stats.put("autoBlocked", (int) filtered.stream().filter(m -> s(m, "autoAction").startsWith("已")).count());
        // 趋势聚合（ClickHouse TimeSeriesStore）：近 24h 按小时分桶的告警计数 + 严重级别分布
        stats.put("hourlyTrend", alertHourlyTrend());
        stats.put("severityTrend", alertSeverityDistribution());

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("items", pageItems);
        resp.put("total", total);
        resp.put("stats", stats);
        resp.put("facets", facets(filtered, List.of("engine", "host", "ip", "process", "severity", "source", "status", "title")));
        resp.put("refreshOptions", List.of(5, 10, 30, 60));
        return resp;
    }

    /** 近 24h 告警按小时趋势（ClickHouse toStartOfHour 聚合）。 */
    private List<Map<String, Object>> alertHourlyTrend() {
        java.time.Instant now = java.time.Instant.now();
        java.time.Instant from = now.minus(24, java.time.temporal.ChronoUnit.HOURS);
        return timeSeriesStore.trend(tenant(), "xdr_alert_trend", from, now,
                        com.dlp.platform.common.storage.TrendBucket.Granularity.HOUR).stream()
                .map(b -> {
                    Map<String, Object> point = new LinkedHashMap<>();
                    point.put("time", b.bucketStart().toString());
                    point.put("count", b.count());
                    return point;
                }).toList();
    }

    /** 告警按严重级别分布（ClickHouse JSONExtract 维度聚合）。 */
    private Map<String, Long> alertSeverityDistribution() {
        java.time.Instant now = java.time.Instant.now();
        java.time.Instant from = now.minus(24, java.time.temporal.ChronoUnit.HOURS);
        return timeSeriesStore.countByDimension(tenant(), "xdr_alert_trend", "severity", from, now);
    }

    public Map<String, Object> queue(Map<String, Object> q) {
        List<Map<String, Object>> all = items("queue");
        String tab = str(q, "tab"), severity = str(q, "severity"), source = str(q, "source"),
                status = str(q, "status"), aiStatus = str(q, "aiStatus"), automation = str(q, "automation"),
                sla = str(q, "sla"), keyword = str(q, "keyword");
        List<Map<String, Object>> filtered = all.stream().filter(m -> {
            if (!tab.isEmpty() && !tab.equals("all") && !tab.equals(s(m, "queue"))) return false;
            if (!severity.isEmpty() && !severity.equals(s(m, "severity"))) return false;
            if (!source.isEmpty() && !source.equals(s(m, "source"))) return false;
            if (!status.isEmpty() && !status.equals(s(m, "status"))) return false;
            if (!aiStatus.isEmpty()) {
                Object auto = ((Map<?, ?>) m.getOrDefault("automation", Map.of())).get("status");
                if (!aiStatus.equals(auto == null ? "" : auto.toString())) return false;
            }
            if (!automation.isEmpty()) {
                boolean elig = Boolean.TRUE.equals(((Map<?, ?>) m.getOrDefault("automation", Map.of())).get("eligible"));
                if (automation.equals("eligible") && !elig) return false;
                if (automation.equals("not_eligible") && elig) return false;
            }
            if (!sla.isEmpty() && !sla.equals(s(m, "sla"))) return false;
            if (!keyword.isEmpty() && !containsAny(m, keyword, "title", "host", "ip", "user", "asset")) return false;
            return true;
        }).collect(Collectors.toList());

        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("all", all.size());
        counts.put("mine", (int) all.stream().filter(m -> "mine".equals(s(m, "queue"))).count());
        counts.put("team", (int) all.stream().filter(m -> "team".equals(s(m, "queue"))).count());
        counts.put("closed", (int) all.stream().filter(m -> "closed".equals(s(m, "status"))).count());
        counts.put("falsePositive", (int) all.stream().filter(m -> "false_positive".equals(s(m, "status"))).count());
        counts.put("aiHandled", (int) all.stream().filter(m -> {
            Object st = ((Map<?, ?>) m.getOrDefault("automation", Map.of())).get("status");
            return "executed".equals(st == null ? "" : st.toString()) || "auto_closed".equals(st == null ? "" : st.toString());
        }).count());
        counts.put("manualReview", (int) all.stream().filter(m -> {
            Object st = ((Map<?, ?>) m.getOrDefault("automation", Map.of())).get("status");
            return "manual_required".equals(st == null ? "" : st.toString());
        }).count());

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("counts", counts);
        resp.put("items", filtered);
        return resp;
    }

    public Map<String, Object> correlation(String keyword) {
        List<Map<String, Object>> all = items("correlation").stream()
                .filter(m -> keyword == null || keyword.isEmpty()
                        || containsAny(m, keyword, "title", "incidentId", "id"))
                .collect(Collectors.toList());
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("activeCases", (int) all.stream().filter(m -> "open".equals(s(m, "status"))).count());
        stats.put("highRiskCases", (int) all.stream().filter(m -> parseInt(s(m, "riskScore")) >= 80).count());
        // crossModule：案例涉及的不同 signal module 数 > 1
        stats.put("crossModule", (int) all.stream().filter(m -> {
            List<?> signals = (List<?>) m.getOrDefault("signals", List.of());
            long modules = signals.stream()
                    .filter(sig -> sig instanceof Map<?, ?>)
                    .map(sig -> String.valueOf(((Map<?, ?>) sig).get("module")))
                    .filter(v -> !v.isEmpty() && !"null".equals(v))
                    .distinct().count();
            return modules > 1;
        }).count());
        stats.put("autoHandled", (int) all.stream().filter(m -> "contained".equals(s(m, "status"))).count());
        stats.put("endpointLinked", (int) all.stream()
                .filter(m -> tagsContain(m, "横向") || tagsContain(m, "凭据") || titleContains(m, "凭") || titleContains(m, "横向"))
                .count());
        stats.put("identityLinked", (int) all.stream().filter(m -> tagsContain(m, "身份")).count());
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("items", all);
        resp.put("stats", stats);
        return resp;
    }

    public Map<String, Object> rules(String keyword, String severity, String source, String category) {
        List<Map<String, Object>> all = items("rule").stream().filter(m ->
                (keyword == null || keyword.isEmpty() || containsAny(m, keyword, "name", "description"))
                        && (severity == null || severity.isEmpty() || severity.equals(s(m, "severity")))
                        && (source == null || source.isEmpty() || source.equals(s(m, "source")))
                        && (category == null || category.isEmpty() || category.equals(s(m, "category"))))
                .collect(Collectors.toList());
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", all.size());
        stats.put("builtIn", (int) all.stream().filter(m -> "built_in".equals(s(m, "category"))).count());
        stats.put("custom", (int) all.stream().filter(m -> "custom".equals(s(m, "category"))).count());
        stats.put("mitre", (int) all.stream().filter(m -> "mitre".equals(s(m, "category"))).count());
        stats.put("disabled", (int) all.stream().filter(m -> "disabled".equals(s(m, "category")) || !Boolean.TRUE.equals(m.get("enabled"))).count());
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("items", all);
        resp.put("stats", stats);
        return resp;
    }

    // ── 威胁狩猎 ─────────────────────────────────────────────────
    public Map<String, Object> huntingDashboard() {
        String t = tenant();
        List<Map<String, Object>> tasks = items("hunt_task");
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("activeTasks", (int) tasks.stream().filter(m -> "active".equals(s(m, "status"))).count());
        metrics.put("savedQueries", items("saved_query").size());
        metrics.put("weeklyHits", timeSeriesStore.count(t, "hunt_weekly_hits"));
        metrics.put("monthlyRuns", timeSeriesStore.count(t, "hunt_monthly_runs"));
        metrics.put("convertedEvents", timeSeriesStore.count(t, "hunt_converted_events"));
        metrics.put("coverage", 72);
        metrics.put("hitsFound", 10);
        metrics.put("averageMttd", "8m32s");
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("metrics", metrics);
        resp.put("tasks", tasks);
        resp.put("recommendations", items("hunt_rec"));
        resp.put("communitySources", List.of("社区威胁情报", "MITRE ATT&CK", "云安全社区", "身份安全社区"));
        return resp;
    }

    public Map<String, Object> huntingQueries() {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("queries", items("saved_query"));
        resp.put("examples", items("query_example"));
        resp.put("fieldGroups", List.of(
                fieldGroup("进程", List.of("process.name", "process.pid", "process.command_line")),
                fieldGroup("网络", List.of("source_ip", "destination_ip", "port", "protocol")),
                fieldGroup("云", List.of("ak", "api", "bucket"))));
        resp.put("languages", List.of(
                lang("EQL", "eql"), lang("KQL", "kql"), lang("Sigma", "sigma"),
                lang("SQL", "sql"), lang("YARA", "yara")));
        resp.put("result", Map.of(
                "columns", List.of(col("time", "时间"), col("host", "主机"), col("process", "进程")),
                "count", 4, "duration", "8s",
                "rows", List.of(Map.of("time", "10:23:00", "host", "win-srv-01", "process", "powershell.exe"))));
        return resp;
    }

    public Map<String, Object> sharedQueries(String category, String keyword, String language) {
        List<Map<String, Object>> all = items("shared_query").stream().filter(m ->
                (keyword == null || keyword.isEmpty() || containsAny(m, keyword, "name", "summary"))
                        && (language == null || language.isEmpty() || language.equals(s(m, "language"))))
                .collect(Collectors.toList());
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("items", all);
        resp.put("categories", all.stream().map(m -> s(m, "language")).distinct().toList());
        return resp;
    }

    public Map<String, Object> mitre() {
        List<Map<String, Object>> all = items("mitre");
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("strong", (int) all.stream().filter(m -> "strong".equals(s(m, "coverage"))).count());
        stats.put("partial", (int) all.stream().filter(m -> "partial".equals(s(m, "coverage"))).count());
        stats.put("gap", (int) all.stream().filter(m -> "gap".equals(s(m, "coverage"))).count());
        // matrix: 按 tactic 分组
        Map<String, List<Map<String, Object>>> byTactic = new LinkedHashMap<>();
        for (Map<String, Object> m : all) {
            byTactic.computeIfAbsent(s(m, "tactic"), k -> new ArrayList<>()).add(m);
        }
        List<Map<String, Object>> matrix = new ArrayList<>();
        for (Map.Entry<String, List<Map<String, Object>>> e : byTactic.entrySet()) {
            matrix.add(Map.of("tactic", e.getKey(), "techniques", e.getValue()));
        }
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("matrix", matrix);
        resp.put("stats", stats);
        resp.put("gaps", all.stream().filter(m -> "gap".equals(s(m, "coverage"))).toList());
        resp.put("topTechniques", all.stream().sorted(Comparator.comparingInt((Map<String, Object> m) -> Integer.parseInt(s(m, "linkedQueries"))).reversed()).limit(5).toList());
        return resp;
    }

    // ── 终端安全 ─────────────────────────────────────────────────
    public Map<String, Object> endpointAssets() {
        List<Map<String, Object>> all = items("endpoint_asset");
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("activeHosts", all.size());
        stats.put("onlineEndpoints", (int) all.stream().filter(m -> "online".equals(s(m, "status"))).count());
        stats.put("offlineEndpoints", (int) all.stream().filter(m -> "offline".equals(s(m, "status"))).count());
        stats.put("riskEndpoints", (int) all.stream().filter(m -> "high".equals(s(m, "risk"))).count());
        stats.put("isolatedHosts", 1);
        stats.put("staleHosts", (int) all.stream().filter(m -> "offline".equals(s(m, "status"))).count());
        stats.put("unmanagedHosts", 0);
        stats.put("unmanagedEndpoints", 0);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("activeAlerts", List.of("rt-1", "rt-3"));
        detail.put("agentStatus", "在线");
        detail.put("agentVersion", "3.2.1");
        detail.put("controls", List.of("主机隔离", "进程终止", "文件隔离"));
        detail.put("cpuUsage", "68%");
        detail.put("diskUsage", "60%");
        detail.put("domain", "corp.local");
        detail.put("hostname", "win-srv-01");
        detail.put("host", "win-srv-01");
        detail.put("ip", "10.0.1.12");
        detail.put("indicators", List.of("PowerShell 编码执行", "lsass 读取"));
        detail.put("isolationStatus", "正常");
        detail.put("lastCommands", List.of("Get-Process", "netstat -ano"));
        detail.put("memoryScanStatus", "已完成");
        detail.put("memoryUsage", "75%");
        detail.put("os", "Windows Server 2019");
        detail.put("owner", "admin01");
        detail.put("policy", "默认主机策略");
        detail.put("quickActions", List.of("隔离", "取证", "终止进程"));
        detail.put("riskScore", 88);
        detail.put("tabs", List.of("概览", "进程", "网络", "告警"));
        detail.put("version", "v1.0");
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("items", all);
        resp.put("stats", stats);
        resp.put("detail", detail);
        return resp;
    }

    public Map<String, Object> hostDetail(String id) {
        // 按 hostId 取；种子仅 h-01，其他回退首行并改 hostId
        List<Map<String, Object>> all = items("host_detail");
        Map<String, Object> detail = all.isEmpty() ? Map.of() : all.get(0);
        if (!all.isEmpty() && !id.equals(s(detail, "hostId"))) {
            Map<String, Object> copy = new LinkedHashMap<>(detail);
            copy.put("hostId", id);
            copy.put("hostname", id);
            copy.put("host", id);
            return copy;
        }
        return detail;
    }

    public Map<String, Object> processMemory(String hostId) {
        return blob("process_memory");
    }

    public Map<String, Object> behavior(String subject) {
        return blob("behavior");
    }

    // ── 网络检测 ─────────────────────────────────────────────────
    public Map<String, Object> networkTraffic(Map<String, Object> q) {
        List<Map<String, Object>> all = items("network_session");
        String keyword = str(q, "keyword"), protocol = str(q, "protocol"),
                verdict = str(q, "verdict"), field = str(q, "field"), fieldValue = str(q, "fieldValue");
        String sort = str(q, "sort");
        int page = intOr(q, "page", 1), size = intOr(q, "pageSize", 20);

        List<Map<String, Object>> filtered = all.stream().filter(m ->
                (keyword.isEmpty() || containsAny(m, keyword, "source", "destination", "sourceIp", "destinationIp", "application"))
                        && eq(m, "protocol", protocol) && eq(m, "verdict", verdict)
                        && (field.isEmpty() || fieldValue.isEmpty() || fieldValue.equals(s(m, field))))
                .collect(Collectors.toList());
        filtered.sort("bytes".equals(sort)
                ? Comparator.comparing((Map<String, Object> m) -> bytesValue(s(m, "bytes"))).reversed()
                : byTime(sort));

        long total = filtered.size();
        PageRequest pr = PageRequest.of(page, size);
        pr.assertWithin(total);
        int from = (int) pr.offset();
        int to = Math.min(from + size, filtered.size());
        List<Map<String, Object>> pageItems = from >= filtered.size() ? List.of() : new ArrayList<>(filtered.subList(from, to));

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalSessions", all.size());
        stats.put("activeSessions", (int) all.stream().filter(m -> "active".equals(s(m, "status"))).count());
        stats.put("blocked", (int) all.stream().filter(m -> "blocked".equals(s(m, "status"))).count());
        stats.put("blockedConnections", stats.get("blocked"));
        stats.put("suspicious", (int) all.stream().filter(m -> "suspicious".equals(s(m, "verdict"))).count());
        stats.put("c2", (int) all.stream().filter(m -> s(m, "destination").contains("c2.evil")).count());
        stats.put("newSessions24h", all.size());
        stats.put("totalTraffic", "23.5MB");
        stats.put("peakThroughput", "50KB/s");
        stats.put("packetsPerSec", "1.2k");
        stats.put("suspiciousTrafficPercent", "25%");

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("items", pageItems);
        resp.put("total", total);
        resp.put("stats", stats);
        resp.put("facets", facets(filtered, List.of("application", "country", "destinationIp", "port", "protocol", "sourceIp", "verdict")));
        resp.put("refreshOptions", List.of(5, 10, 30, 60));
        return resp;
    }

    public Map<String, Object> ids(Map<String, Object> q) {
        List<Map<String, Object>> all = items("ids_alert");
        String keyword = str(q, "keyword"), severity = str(q, "severity"),
                classification = str(q, "classification"), ruleset = str(q, "ruleset"),
                field = str(q, "field"), fieldValue = str(q, "fieldValue");
        String sort = str(q, "sort");
        int page = intOr(q, "page", 1), size = intOr(q, "pageSize", 20);

        List<Map<String, Object>> filtered = all.stream().filter(m ->
                (keyword.isEmpty() || containsAny(m, keyword, "signatureName", "sourceIp", "destinationIp", "category"))
                        && eq(m, "severity", severity) && eq(m, "classification", classification)
                        && eq(m, "ruleset", ruleset)
                        && (field.isEmpty() || fieldValue.isEmpty() || fieldValue.equals(s(m, field))))
                .collect(Collectors.toList());
        filtered.sort(byTime(sort).thenComparing(m -> severityRank(s(m, "severity"))));

        long total = filtered.size();
        PageRequest pr = PageRequest.of(page, size);
        pr.assertWithin(total);
        int from = (int) pr.offset();
        int to = Math.min(from + size, filtered.size());
        List<Map<String, Object>> pageItems = from >= filtered.size() ? List.of() : new ArrayList<>(filtered.subList(from, to));

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("alerts24h", all.size());
        stats.put("newAlerts1h", (int) all.stream().filter(m -> s(m, "time").compareTo("2026-07-12 09:30:00") > 0).count());
        stats.put("critical", countSeverity(all, "critical"));
        stats.put("high", countSeverity(all, "high"));
        stats.put("medium", countSeverity(all, "medium"));
        stats.put("low", countSeverity(all, "low"));
        stats.put("dropped", (int) all.stream().filter(m -> "drop".equals(s(m, "action"))).count());
        stats.put("blockedIps", 3);
        stats.put("rulesTotal", 6);
        stats.put("rulesetsActive", 2);
        stats.put("enabledRate", "100%");

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("items", pageItems);
        resp.put("total", total);
        resp.put("stats", stats);
        resp.put("facets", facets(filtered, List.of("application", "classification", "destinationIp", "eventType", "protocol", "ruleset", "severity", "signatureId", "sourceIp")));
        resp.put("rulesets", List.of(
                Map.of("name", "ET-open", "enabled", true, "rules", 4, "enabledRules", 4, "hit24h", 4, "version", "7.0", "coverage", "基础", "updatedAt", "2026-07-01"),
                Map.of("name", "ET-pro", "enabled", true, "rules", 2, "enabledRules", 2, "hit24h", 2, "version", "7.0", "coverage", "增强", "updatedAt", "2026-07-01")));
        resp.put("refreshOptions", List.of(5, 10, 30, 60));
        return resp;
    }

    public Map<String, Object> sandbox() {
        return blob("sandbox");
    }

    // ── 云工作负载 ───────────────────────────────────────────────
    public Map<String, Object> cloudContainer() {
        return blob("cloud_container");
    }

    public Map<String, Object> cloudDiscovery() {
        return blob("cloud_discovery");
    }

    public Map<String, Object> cloudServerless() {
        return blob("cloud_serverless");
    }

    // ── 辅助 ─────────────────────────────────────────────────────
    private static String str(Map<String, Object> q, String k) {
        Object v = q.get(k);
        return v == null ? "" : v.toString();
    }

    private static int intOr(Map<String, Object> q, String k, int def) {
        Object v = q.get(k);
        if (v == null || v.toString().isEmpty()) return def;
        try {
            return Integer.parseInt(v.toString());
        } catch (NumberFormatException e) {
            throw new ValidationException("参数 " + k + " 必须为整数，实际：" + v);
        }
    }

    private static boolean containsAny(Map<String, Object> m, String keyword, String... fields) {
        String kw = keyword.toLowerCase();
        for (String f : fields) {
            Object v = m.get(f);
            if (v != null && v.toString().toLowerCase().contains(kw)) return true;
        }
        return false;
    }

    private static int countSeverity(List<Map<String, Object>> list, String sev) {
        return (int) list.stream().filter(m -> sev.equals(s(m, "severity"))).count();
    }

    private static boolean tagsContain(Map<String, Object> m, String tag) {
        return ((List<?>) m.getOrDefault("tags", List.of())).stream().anyMatch(t -> tag.equals(String.valueOf(t)));
    }

    private static boolean titleContains(Map<String, Object> m, String kw) {
        return s(m, "title").contains(kw);
    }

    private static int parseInt(String v) {
        try {
            return v.isEmpty() ? 0 : Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 解析 "2.3MB"/"500KB"/"120B" → 字节数（排序用）。 */
    private static long bytesValue(String v) {
        if (v == null || v.isEmpty()) {
            return 0;
        }
        String s = v.trim().toUpperCase();
        try {
            double n = Double.parseDouble(s.replaceAll("[^0-9.]", ""));
            if (s.endsWith("GB")) return (long) (n * 1_073_741_824);
            if (s.endsWith("MB")) return (long) (n * 1_048_576);
            if (s.endsWith("KB")) return (long) (n * 1024);
            return (long) n;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static int severityRank(String sev) {
        return switch (sev) {
            case "critical" -> 0;
            case "high" -> 1;
            case "medium" -> 2;
            default -> 3;
        };
    }

    private static Comparator<Map<String, Object>> byTime(String sort) {
        Comparator<Map<String, Object>> c = Comparator.comparing(m -> s(m, "time"));
        return "oldest".equals(sort) ? c : c.reversed();
    }

    private static Map<String, List<Map<String, Object>>> facets(List<Map<String, Object>> items, List<String> keys) {
        Map<String, List<Map<String, Object>>> out = new LinkedHashMap<>();
        for (String k : keys) {
            Map<String, Long> counts = new LinkedHashMap<>();
            for (Map<String, Object> m : items) {
                String v = s(m, k);
                if (v.isEmpty()) continue;
                counts.merge(v, 1L, Long::sum);
            }
            List<Map<String, Object>> facet = new ArrayList<>();
            counts.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).forEach(e ->
                    facet.add(Map.of("value", e.getKey(), "count", e.getValue())));
            out.put(k, facet);
        }
        return out;
    }

    private static Map<String, Object> fieldGroup(String name, List<String> fields) {
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("name", name);
        g.put("description", name + "相关字段");
        g.put("fields", fields);
        return g;
    }

    private static Map<String, Object> lang(String label, String value) {
        return Map.of("label", label, "value", value);
    }

    private static Map<String, Object> col(String key, String label) {
        return Map.of("key", key, "label", label);
    }
}

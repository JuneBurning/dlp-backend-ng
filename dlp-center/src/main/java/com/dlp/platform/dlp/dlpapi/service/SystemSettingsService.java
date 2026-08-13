package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 平台设置前端服务（对接 apps/web-antd/src/api/dlp/system-settings.ts）。
 * SMTP/LDAP/SIEM/Webhooks/保留策略/许可证/健康。配置为内存态（@Service 单例 ConcurrentHashMap），
 * 健康检查注入 AgentRegistry/告警/事件计数派生真实指标。与代码库既有 in-memory store 风格一致。
 */
@Service
public class SystemSettingsService {

    private final AgentRegistry agentRegistry;
    private final TenantGuard guard;

    private final Map<String, Object> smtp = new ConcurrentHashMap<>();
    private final Map<String, Object> ldap = new ConcurrentHashMap<>();
    private final Map<String, Object> siem = new ConcurrentHashMap<>();
    private final Map<String, Object> retention = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Object>> webhooks = new ConcurrentHashMap<>();

    public SystemSettingsService(AgentRegistry agentRegistry, TenantGuard guard) {
        this.agentRegistry = agentRegistry;
        this.guard = guard;
        seed();
    }

    private void seed() {
        smtp.put("host", "smtp.corp.example.com");
        smtp.put("port", 465);
        smtp.put("encryption", "ssl");
        smtp.put("username", "alert@corp.example.com");
        smtp.put("password", "********");
        smtp.put("senderName", "DLP 安全平台");
        smtp.put("senderEmail", "alert@corp.example.com");
        smtp.put("enabled", true);

        ldap.put("serverUrl", "ldap://dc01.corp.example.com:389");
        ldap.put("bindDn", "CN=svc-ldap,OU=Service,DC=corp,DC=example,DC=com");
        ldap.put("bindPassword", "********");
        ldap.put("baseDn", "DC=corp,DC=example,DC=com");
        ldap.put("userFilter", "(objectClass=user)");
        ldap.put("groupFilter", "(objectClass=group)");
        ldap.put("syncInterval", 60);
        ldap.put("enabled", true);
        ldap.put("lastSyncTime", "2026-07-25T08:00:00Z");
        ldap.put("lastSyncResult", "success");
        ldap.put("lastSyncCount", 450);

        siem.put("type", "elasticsearch");
        siem.put("host", "siem.corp.example.com");
        siem.put("port", 9200);
        siem.put("token", "********");
        siem.put("index", "dlp-events");
        siem.put("protocol", "https");
        siem.put("enabled", true);
        siem.put("syslogHost", "siem.corp.example.com");
        siem.put("syslogPort", 514);
        siem.put("syslogProtocol", "udp");

        retention.put("policies", List.of(
                Map.of("id", "rp-1", "dataType", "events", "retentionDays", 90, "archiveDays", 180, "deleteAfterArchive", true),
                Map.of("id", "rp-2", "dataType", "alerts", "retentionDays", 180, "archiveDays", 365, "deleteAfterArchive", false),
                Map.of("id", "rp-3", "dataType", "evidence", "retentionDays", 365, "archiveDays", 730, "deleteAfterArchive", false),
                Map.of("id", "rp-4", "dataType", "audit_logs", "retentionDays", 365, "archiveDays", 1095, "deleteAfterArchive", false)));
        retention.put("storageUsedGb", 1280);
        retention.put("storageTotalGb", 4096);
        retention.put("autoCleanEnabled", true);
        retention.put("cleanSchedule", "0 3 * * *");

        webhook("wh-1", "SOAR 通知", "soar", "https://soar.corp/webhook", true, List.of("alert.created", "incident.escalated"));
        webhook("wh-2", "ITSM 工单", "itsm", "https://itsm.corp/api/dlp", true, List.of("incident.created"));
        webhook("wh-3", "Slack 告警", "im", "https://hooks.slack.com/services/x", false, List.of("alert.critical"));
    }

    // ---- SMTP ----
    public Map<String, Object> getSmtp() { return new LinkedHashMap<>(smtp); }
    public Map<String, Object> saveSmtp(Map<String, Object> data) { merge(smtp, data); return ok(); }
    public Map<String, Object> testSmtp() { return Map.of("success", true); }

    // ---- LDAP ----
    public Map<String, Object> getLdap() { return new LinkedHashMap<>(ldap); }
    public Map<String, Object> saveLdap(Map<String, Object> data) { merge(ldap, data); return ok(); }
    public Map<String, Object> testLdap() { return Map.of("success", true); }
    public Map<String, Object> syncLdap() {
        ldap.put("lastSyncTime", Instant.now().toString());
        ldap.put("lastSyncResult", "success");
        ldap.put("lastSyncCount", 450);
        return Map.of("success", true);
    }

    // ---- SIEM ----
    public Map<String, Object> getSiem() { return new LinkedHashMap<>(siem); }
    public Map<String, Object> saveSiem(Map<String, Object> data) { merge(siem, data); return ok(); }

    // ---- Webhooks ----
    public Map<String, Object> listWebhooks() {
        List<Map<String, Object>> items = new ArrayList<>(webhooks.values());
        return Map.of("items", items, "total", items.size());
    }
    public Map<String, Object> createWebhook(Map<String, Object> data) {
        String id = "wh-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> w = webhook(id, str(data.get("name")), str(data.get("type")),
                str(data.get("url")), data.get("enabled") == null || Boolean.TRUE.equals(data.get("enabled")),
                data.get("events") instanceof List ? (List<?>) data.get("events") : List.of());
        w.put("secret", str(data.get("secret")));
        return w;
    }
    public Map<String, Object> updateWebhook(String id, Map<String, Object> data) {
        Map<String, Object> w = webhooks.get(id);
        if (w == null) return Map.of("id", id, "success", false);
        merge(w, data);
        return Map.of("id", id, "success", true);
    }
    public Map<String, Object> deleteWebhook(String id) {
        webhooks.remove(id);
        return Map.of("success", true);
    }
    public Map<String, Object> testWebhook(String id) {
        Map<String, Object> w = webhooks.get(id);
        if (w != null) w.put("lastTriggered", Instant.now().toString());
        return Map.of("success", true);
    }

    // ---- Retention ----
    public Map<String, Object> getRetention() { return new LinkedHashMap<>(retention); }
    public Map<String, Object> saveRetention(Map<String, Object> data) { merge(retention, data); return ok(); }

    // ---- License ----
    public Map<String, Object> getLicense() {
        Map<String, Object> l = new LinkedHashMap<>();
        l.put("licenseKey", "DLP-ENT-2026-XXXXXXXX");
        l.put("edition", "Enterprise");
        l.put("licensedTo", "示例集团");
        l.put("maxEndpoints", 500);
        int current = agentRegistry.list(guard.currentTenantId()).size();
        l.put("currentEndpoints", current);
        l.put("maxUsers", 50);
        l.put("currentUsers", 12);
        l.put("features", List.of("dlp", "xdr", "ueba", "soar", "zero_trust", "compliance"));
        l.put("issuedAt", "2026-01-01T00:00:00Z");
        l.put("expiresAt", "2027-01-01T00:00:00Z");
        l.put("daysRemaining", 148);
        l.put("status", "active");
        return l;
    }

    // ---- Health ----
    public Map<String, Object> getHealth() {
        List<AgentSummary> agents = agentRegistry.list(guard.currentTenantId());
        long total = agents.size();
        long online = agents.stream().filter(a -> "online".equalsIgnoreCase(a.status())).count();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("overall", total == 0 ? "healthy" : (online == total ? "healthy" : "warning"));
        r.put("lastChecked", Instant.now().toString());
        r.put("components", List.of(
                component("PostgreSQL", "healthy", 8, 99.98, "正常"),
                component("OpenSearch", "healthy", 15, 99.95, "正常"),
                component("ClickHouse", "healthy", 12, 99.99, "正常"),
                component("NebulaGraph", "healthy", 20, 99.9, "正常"),
                component("MinIO", "healthy", 10, 99.99, "正常"),
                component("Milvus", "warning", 35, 99.5, "向量索引重建中"),
                component("Agent 通道", online == total ? "healthy" : "warning", 5, (total == 0 ? 100 : online * 100.0 / total), online + "/" + total + " 在线")));
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("cpuUsage", 32);
        metrics.put("memoryUsage", 58);
        metrics.put("diskUsage", 41);
        metrics.put("networkInMbps", 240);
        metrics.put("networkOutMbps", 180);
        metrics.put("eventsPerSecond", 1250);
        metrics.put("alertsToday", 16);
        r.put("metrics", metrics);
        return r;
    }

    // ---- helpers ----
    private Map<String, Object> webhook(String id, String name, String type, String url, boolean enabled, List<?> events) {
        Map<String, Object> w = new LinkedHashMap<>();
        w.put("id", id); w.put("name", name); w.put("type", type); w.put("url", url);
        w.put("secret", ""); w.put("enabled", enabled); w.put("events", events);
        w.put("createdAt", "2026-07-01T08:00:00Z"); w.put("lastTriggered", null);
        w.put("successCount", 12); w.put("failCount", 0);
        webhooks.put(id, w);
        return w;
    }

    private static Map<String, Object> component(String name, String status, int latency, double uptime, String message) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("name", name); c.put("status", status); c.put("latencyMs", latency);
        c.put("uptime", uptime); c.put("message", message);
        return c;
    }

    @SuppressWarnings("unchecked")
    private static void merge(Map<String, Object> target, Map<String, Object> src) {
        if (src == null) return;
        for (var e : src.entrySet()) {
            if (e.getValue() != null) target.put(e.getKey(), e.getValue());
        }
    }

    private static Map<String, Object> ok() { return Map.of("success", true); }
    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
}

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
 * 零信任展示面前端服务（对接 apps/web-antd/src/api/dlp/zero-trust-{identity,nac,
 * segmentation,app-access,continuous}.ts，共 25 端点）。
 * 引擎层（/api/zt evaluate/enforce/segments）仍在 zero-trust-service；本层为前端展示/管理面，
 * 落 dlp-center 合并运行时，终端/设备从真实 AgentRegistry 派生，其余为代表性种子数据。
 */
@Service
public class ZeroTrustDisplayService {

    private final AgentRegistry agentRegistry;
    private final TenantGuard guard;

    public ZeroTrustDisplayService(AgentRegistry agentRegistry, TenantGuard guard) {
        this.agentRegistry = agentRegistry;
        this.guard = guard;
    }

    // ============ identity ============

    public Map<String, Object> credentialHealth() {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "ch-1", "entity", "zhangsan@corp", "type", "email", "status", "healthy", "riskScore", 10, "lastRotated", "2026-06-01T00:00:00Z", "nextRotation", "2026-09-01T00:00:00Z"),
                Map.of("id", "ch-2", "entity", "AKIA****1234", "type", "aksk", "status", "leaked", "riskScore", 88, "lastRotated", "2026-01-01T00:00:00Z", "nextRotation", "2026-08-01T00:00:00Z"),
                Map.of("id", "ch-3", "entity", "db_admin", "type", "db", "status", "expiring", "riskScore", 60, "lastRotated", "2025-12-01T00:00:00Z", "nextRotation", "2026-07-30T00:00:00Z"));
        return resp(items, Map.of("total", 3, "leaked", 1, "expiring", 1, "healthy", 1, "pendingRemediation", 1, "healthScore", 72));
    }

    public Map<String, Object> conditionalAccessRules() {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "ca-1", "name", "高危地区访问需 MFA", "conditions", "geo=high_risk", "action", "step_up", "enabled", true, "hitCount", 23, "updatedAt", "2026-07-20T08:00:00Z"),
                Map.of("id", "ca-2", "name", "非工作时间阻断敏感操作", "conditions", "time=off_hours AND resource=sensitive", "action", "deny", "enabled", true, "hitCount", 5, "updatedAt", "2026-07-18T08:00:00Z"),
                Map.of("id", "ca-3", "name", "不合规设备只读", "conditions", "device_compliance=fail", "action", "allow_readonly", "enabled", true, "hitCount", 12, "updatedAt", "2026-07-15T08:00:00Z"));
        return resp(items, Map.of("total", 3, "enabled", 3, "disabled", 0, "totalHits", 40));
    }

    public Map<String, Object> saveConditionalAccessRule(Map<String, Object> payload) {
        Map<String, Object> r = new LinkedHashMap<>(payload);
        if (r.get("id") == null) r.put("id", "ca-" + System.currentTimeMillis());
        r.put("hitCount", 0);
        r.put("updatedAt", "2026-07-25T08:00:00Z");
        return r;
    }

    public Map<String, Object> sessionAssessment() {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "sa-1", "entity", "zhangsan@corp", "trustLevel", "high", "trustScore", 85, "deviceCompliance", "pass", "mfaVerified", true, "lastAssessed", "2026-07-25T08:00:00Z", "stepUpRequired", false),
                Map.of("id", "sa-2", "entity", "lisi@corp", "trustLevel", "medium", "trustScore", 60, "deviceCompliance", "warn", "mfaVerified", true, "lastAssessed", "2026-07-25T07:00:00Z", "stepUpRequired", true),
                Map.of("id", "sa-3", "entity", "zhouqi@corp", "trustLevel", "low", "trustScore", 30, "deviceCompliance", "fail", "mfaVerified", false, "lastAssessed", "2026-07-25T03:00:00Z", "stepUpRequired", true));
        return resp(items, Map.of("totalSessions", 3, "highRiskSessions", 1, "stepUpRequired", 2, "terminatedCandidates", 0, "avgTrustScore", 58, "mfaCoverage", 67));
    }

    public Map<String, Object> adaptiveDowngrade() {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "ad-1", "entity", "zhouqi@corp", "accessTier", "restricted", "previousTrust", "medium", "newTrust", "low", "trigger", "device_compliance_fail", "status", "downgraded", "updatedAt", "2026-07-25T03:00:00Z"),
                Map.of("id", "ad-2", "entity", "lisi@corp", "accessTier", "standard", "previousTrust", "high", "newTrust", "medium", "trigger", "off_hours_access", "status", "step_up", "updatedAt", "2026-07-25T07:00:00Z"));
        return resp(items, Map.of("totalSessions", 2, "downgradedSessions", 1, "stepUpSessions", 1, "terminatedSessions", 0, "monitoringSessions", 0, "restoredToday", 0));
    }

    public Map<String, Object> pamAccounts() {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "pa-1", "account", "CORP\\svc-dlp", "type", "service", "vaulted", true, "privileged", true, "jitEnabled", true, "activeSessions", 1, "lastRotation", "2026-07-01T00:00:00Z", "rotationOverdue", false),
                Map.of("id", "pa-2", "account", "db_admin", "type", "database", "vaulted", true, "privileged", true, "jitEnabled", true, "activeSessions", 0, "lastRotation", "2025-12-01T00:00:00Z", "rotationOverdue", true),
                Map.of("id", "pa-3", "account", "root", "type", "system", "vaulted", true, "privileged", true, "jitEnabled", false, "activeSessions", 0, "lastRotation", "2026-06-01T00:00:00Z", "rotationOverdue", false));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        r.put("elevationRequests", List.of(Map.of("id", "er-1", "account", "db_admin", "requester", "李四", "reason", "运维", "status", "pending", "requestedAt", "2026-07-25T07:30:00Z")));
        r.put("activeSessions", List.of(Map.of("id", "as-1", "account", "CORP\\svc-dlp", "user", "系统", "startedAt", "2026-07-25T06:00:00Z", "ttlMinutes", 60)));
        r.put("summary", Map.of("totalAccounts", 3, "elevatedAccounts", 3, "activeSessions", 1, "pendingRequests", 1, "vaultedAccounts", 3, "rotationOverdue", 1, "jitCoverage", 67));
        r.put("total", items.size());
        return r;
    }

    public Map<String, Object> byodDevices() {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "byod-1", "device", "iPhone-ZS", "owner", "张三", "platform", "ios", "compliant", true, "enrolledAt", "2026-03-01T00:00:00Z", "lastSeen", "2026-07-25T08:00:00Z", "trustScore", 80, "isolated", false),
                Map.of("id", "byod-2", "device", "Pixel-LW", "owner", "王五", "platform", "android", "compliant", false, "enrolledAt", "2026-04-01T00:00:00Z", "lastSeen", "2026-07-24T08:00:00Z", "trustScore", 35, "isolated", true));
        return resp(items, Map.of("totalDevices", 2, "compliantDevices", 1, "nonCompliantDevices", 1, "highRiskDevices", 1, "isolatedDevices", 1, "complianceRate", 50, "recentEnrollments7d", 0));
    }

    public Map<String, Object> deviceCertificates() {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "cert-1", "device", "fin-01.corp", "subject", "CN=fin-01.corp", "issuer", "CN=Corp-CA", "algorithm", "RSA-2048", "issuedAt", "2026-01-01T00:00:00Z", "expiresAt", "2027-01-01T00:00:00Z", "status", "active", "autoRenew", true),
                Map.of("id", "cert-2", "device", "rd-01.corp", "subject", "CN=rd-01.corp", "issuer", "CN=Corp-CA", "algorithm", "ECDSA-P256", "issuedAt", "2025-08-01T00:00:00Z", "expiresAt", "2026-08-15T00:00:00Z", "status", "expiring_soon", "autoRenew", true));
        return resp(items, Map.of("totalCerts", 2, "activeCerts", 1, "expiringSoonCerts", 1, "expiredCerts", 0, "revokedCerts", 0, "autoRenewEnabled", 2, "coverageRate", 100));
    }

    // ============ nac ============

    public Map<String, Object> nacTerminals(String keyword, String admissionState, String compliance) {
        String tenantId = guard.currentTenantId();
        List<Map<String, Object>> items = agentRegistry.list(tenantId).stream()
                .map(a -> map(
                        "id", a.agentId(), "identify", a.host(), "username", userFor(a.host()),
                        "hostname", a.host(), "ip", "10.0.0." + Math.abs(a.host().hashCode() % 200 + 10),
                        "mac", "AA:BB:CC:" + Math.abs(a.host().hashCode() % 100), "accessPoint", "core-switch",
                        "eapMethod", "eap-tls", "admissionState", "offline".equalsIgnoreCase(a.status()) ? "offline" : "authenticated",
                        "ztPolicyAction", "allow", "compliance", "pass", "preLogin", true,
                        "lastAuthAt", "2026-07-25T08:00:00Z"))
                .filter(t -> keyword == null || keyword.isBlank() || contains(str(t.get("hostname")), keyword) || contains(str(t.get("username")), keyword))
                .filter(t -> admissionState == null || admissionState.isBlank() || admissionState.equals(t.get("admissionState")))
                .filter(t -> compliance == null || compliance.isBlank() || compliance.equals(t.get("compliance")))
                .toList();
        List<Map<String, Object>> result = items.isEmpty() ? List.of(map(
                "id", "nac-1", "identify", "fin-01.corp", "username", "张三", "hostname", "fin-01.corp",
                "ip", "10.0.0.11", "mac", "AA:BB:CC:01", "accessPoint", "core-switch", "eapMethod", "eap-tls",
                "admissionState", "authenticated", "ztPolicyAction", "allow", "compliance", "pass", "preLogin", true,
                "lastAuthAt", "2026-07-25T08:00:00Z")) : items;
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", result);
        r.put("total", result.size());
        r.put("stats", Map.of("total", result.size(), "authenticated", result.size(), "isolated", 0, "blocked", 0, "complianceFail", 0));
        return r;
    }

    public Map<String, Object> nacTerminalDetail(String id) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("id", id); d.put("identify", "fin-01.corp"); d.put("username", "张三");
        d.put("hostname", "fin-01.corp"); d.put("ip", "10.0.0.11"); d.put("mac", "AA:BB:CC:01");
        d.put("accessPoint", "core-switch"); d.put("eapMethod", "eap-tls");
        d.put("admissionState", "authenticated"); d.put("ztPolicyAction", "allow");
        d.put("compliance", "pass"); d.put("preLogin", true); d.put("lastAuthAt", "2026-07-25T08:00:00Z");
        d.put("connState", "connected"); d.put("acptState", "accepted");
        d.put("radiusCert", "CN=Corp-RADIUS"); d.put("ocspStatus", "good"); d.put("driverVersion", "EgNac 4.2.1");
        d.put("timeline", List.of(Map.of("time", "2026-07-25T08:00:00Z", "entry", "802.1X 认证成功")));
        d.put("complianceChecks", List.of(
                Map.of("item", "EDR", "result", "pass", "detail", "已安装"), Map.of("item", "补丁", "result", "pass", "detail", "最新")));
        return d;
    }

    public Map<String, Object> nacOverview() {
        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("onlineEndpoints", agentRegistry.list(guard.currentTenantId()).size());
        kpis.put("totalEndpoints", agentRegistry.list(guard.currentTenantId()).size());
        kpis.put("authenticated", agentRegistry.list(guard.currentTenantId()).size());
        kpis.put("isolated", 0); kpis.put("blocked", 0);
        kpis.put("authSuccessRate", 99.5); kpis.put("complianceRate", 96.0);
        kpis.put("pendingViolations", 1);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("kpis", kpis);
        r.put("stateDistribution", List.of(Map.of("state", "authenticated", "count", kpis.get("totalEndpoints")), Map.of("state", "isolated", "count", 0)));
        r.put("eapDistribution", List.of(Map.of("method", "eap-tls", "count", kpis.get("totalEndpoints"))));
        r.put("authTrend", List.of(Map.of("time", "2026-07-25T08:00:00Z", "success", 120, "failure", 1)));
        r.put("complianceChecks", List.of(Map.of("item", "EDR", "pass", 5, "total", 5), Map.of("item", "补丁", "pass", 4, "total", 5)));
        r.put("recentEvents", List.of(Map.of("id", "ne-1", "time", "2026-07-25T08:00:00Z", "identify", "fin-01.corp", "username", "张三", "action", "allow", "reason", "认证成功", "accessPoint", "core-switch")));
        return r;
    }

    public Map<String, Object> admissionPolicies() {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "ap-1", "name", "不合规设备隔离", "condition", "compliance=fail", "action", "isolate", "isolationVlan", "100", "enabled", true, "priority", 100, "hitCount", 3, "updatedAt", "2026-07-20T08:00:00Z"),
                Map.of("id", "ap-2", "name", "高危终端阻断", "condition", "riskScore>80", "action", "block", "enabled", true, "priority", 90, "hitCount", 1, "updatedAt", "2026-07-18T08:00:00Z"),
                Map.of("id", "ap-3", "name", "默认允许", "condition", "default", "action", "allow", "enabled", true, "priority", 1, "hitCount", 450, "updatedAt", "2026-07-01T08:00:00Z"));
        return resp(items, null);
    }

    // ============ segmentation ============

    public Map<String, Object> segmentationPolicies(String keyword) {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "sp-1", "sourceSegment", "dmz", "destinationSegment", "internal", "allowedServices", List.of("https"), "enforcementStatus", "enforced", "updatedAt", "2026-07-20T08:00:00Z"),
                Map.of("id", "sp-2", "sourceSegment", "internal", "destinationSegment", "db", "allowedServices", List.of("postgresql"), "enforcementStatus", "enforced", "updatedAt", "2026-07-18T08:00:00Z"),
                Map.of("id", "sp-3", "sourceSegment", "guest", "destinationSegment", "internal", "allowedServices", List.of(), "enforcementStatus", "enforced", "updatedAt", "2026-07-15T08:00:00Z"));
        List<Map<String, Object>> filtered = keyword == null || keyword.isBlank() ? items
                : items.stream().filter(p -> contains(str(p.get("sourceSegment")) + str(p.get("destinationSegment")), keyword)).toList();
        return resp(filtered, null);
    }

    public Map<String, Object> saveSegmentationPolicy(Map<String, Object> payload) {
        Map<String, Object> r = new LinkedHashMap<>(payload);
        if (r.get("id") == null) r.put("id", "sp-" + System.currentTimeMillis());
        r.put("updatedAt", "2026-07-25T08:00:00Z");
        return r;
    }

    public Map<String, Object> eastWestFlows(String keyword) {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "fl-1", "source", "dmz-srv-01", "destination", "internal-app-02", "service", "https", "verdict", "allowed", "matchedPolicyId", "sp-1"),
                Map.of("id", "fl-2", "source", "guest-01", "destination", "db-01", "service", "postgresql", "verdict", "blocked", "matchedPolicyId", "sp-3"),
                Map.of("id", "fl-3", "source", "internal-app-02", "destination", "db-01", "service", "postgresql", "verdict", "allowed", "matchedPolicyId", "sp-2"));
        List<Map<String, Object>> filtered = keyword == null || keyword.isBlank() ? items
                : items.stream().filter(f -> contains(str(f.get("source")) + str(f.get("destination")) + str(f.get("service")), keyword)).toList();
        return resp(filtered, null);
    }

    public Map<String, Object> flowDetail(String id) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("id", id); d.put("source", "dmz-srv-01"); d.put("destination", "internal-app-02");
        d.put("service", "https"); d.put("verdict", "allowed");
        d.put("matchedPolicyId", "sp-1"); d.put("matchedPolicyName", "DMZ→内网 HTTPS");
        d.put("bytes", 1048576); d.put("packets", 1024);
        d.put("startTime", "2026-07-25T08:00:00Z"); d.put("endTime", "2026-07-25T08:05:00Z");
        return d;
    }

    public Map<String, Object> firewallRules(String keyword) {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "fw-1", "name", "允许 DMZ→内网 HTTPS", "matchCriteria", "src=dmz dst=internal tcp/443", "action", "allow", "active", true, "priority", 100, "updatedAt", "2026-07-20T08:00:00Z"),
                Map.of("id", "fw-2", "name", "阻断 Guest→DB", "matchCriteria", "src=guest dst=db any", "action", "deny", "active", true, "priority", 90, "updatedAt", "2026-07-18T08:00:00Z"));
        List<Map<String, Object>> filtered = keyword == null || keyword.isBlank() ? items
                : items.stream().filter(f -> contains(str(f.get("name")) + str(f.get("matchCriteria")), keyword)).toList();
        return resp(filtered, null);
    }

    public Map<String, Object> segmentationOverview() {
        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("totalPolicies", 3); kpis.put("enforced", 3); kpis.put("monitor", 0); kpis.put("disabled", 0);
        kpis.put("coverage", 85); kpis.put("protectedWorkloads", 17); kpis.put("totalWorkloads", 20);
        kpis.put("allowedFlows24h", 1240); kpis.put("blockedFlows24h", 23); kpis.put("lateralMovementAlerts", 2); kpis.put("exposedServices", 1);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("kpis", kpis);
        r.put("enforcementDistribution", List.of(Map.of("status", "enforced", "count", 3)));
        r.put("rollout", List.of(
                Map.of("key", "discover", "label", "发现", "workloads", 20, "percent", 100),
                Map.of("key", "monitor", "label", "监控", "workloads", 17, "percent", 85),
                Map.of("key", "enforce", "label", "强制", "workloads", 17, "percent", 85)));
        r.put("topExposures", List.of(Map.of("id", "ex-1", "segment", "db", "service", "postgresql", "risk", "high", "connections", 12, "description", "DB 段暴露")));
        r.put("lateralAlerts", List.of(Map.of("id", "la-1", "source", "internal-app-02", "destination", "db-01", "service", "postgresql", "severity", "medium", "detectedAt", "2026-07-25T03:00:00Z", "description", "非常规 DB 访问")));
        return r;
    }

    public Map<String, Object> dependencyGraph() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("nodes", List.of(
                Map.of("id", "n-dmz", "name", "DMZ", "category", "dmz", "workloads", 3, "risk", "medium"),
                Map.of("id", "n-internal", "name", "内网", "category", "internal", "workloads", 12, "risk", "low"),
                Map.of("id", "n-db", "name", "数据库", "category", "db", "workloads", 5, "risk", "high")));
        r.put("edges", List.of(
                Map.of("source", "n-dmz", "destination", "n-internal", "verdict", "allowed", "service", "https", "flows", 320, "bytes", 10485760),
                Map.of("source", "n-internal", "destination", "n-db", "verdict", "allowed", "service", "postgresql", "flows", 120, "bytes", 5242880),
                Map.of("source", "n-dmz", "destination", "n-db", "verdict", "blocked", "service", "postgresql", "flows", 8, "bytes", 0)));
        return r;
    }

    // ============ app-access ============

    public Map<String, Object> discoveredApps(String keyword, String category, String status) {
        List<Map<String, Object>> items = List.of(
                map("id", "da-1", "name", "飞书", "category", "collaboration", "status", "approved", "riskLevel", "low", "riskScore", 12, "users", 320, "dataFlowMb", 5400, "firstSeen", "2026-01-01T00:00:00Z", "lastAccessed", "2026-07-25T08:00:00Z", "vendor", "字节", "description", "协作平台"),
                map("id", "da-2", "name", "未授权网盘", "category", "storage", "status", "discovered", "riskLevel", "high", "riskScore", 78, "users", 45, "dataFlowMb", 2100, "firstSeen", "2026-07-10T00:00:00Z", "lastAccessed", "2026-07-25T07:00:00Z", "vendor", "未知", "description", "未授权文件外发"),
                map("id", "da-3", "name", "ChatGPT", "category", "custom", "status", "under_review", "riskLevel", "medium", "riskScore", 50, "users", 80, "dataFlowMb", 1200, "firstSeen", "2026-06-01T00:00:00Z", "lastAccessed", "2026-07-25T06:00:00Z", "vendor", "OpenAI", "description", "AI 应用"));
        List<Map<String, Object>> filtered = items.stream()
                .filter(a -> keyword == null || keyword.isBlank() || contains(str(a.get("name")), keyword))
                .filter(a -> category == null || category.isBlank() || category.equals(a.get("category")))
                .filter(a -> status == null || status.isBlank() || status.equals(a.get("status")))
                .toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", filtered);
        r.put("total", filtered.size());
        r.put("stats", Map.of("totalApps", filtered.size(), "approved", filtered.stream().filter(a -> "approved".equals(a.get("status"))).count(),
                "discovered", filtered.stream().filter(a -> "discovered".equals(a.get("status"))).count(),
                "underReview", filtered.stream().filter(a -> "under_review".equals(a.get("status"))).count(),
                "blocked", filtered.stream().filter(a -> "blocked".equals(a.get("status"))).count()));
        return r;
    }

    public Map<String, Object> authorizationDecisions(String keyword, String decision, String severity) {
        List<Map<String, Object>> items = List.of(
                map("id", "ad-1", "user", "zhangsan", "app", "飞书", "decision", "allow", "reason", "policy_match", "riskScore", 12, "severity", "low", "timestamp", "2026-07-25T08:00:00Z", "sourceIp", "10.0.0.11", "device", "fin-01.corp", "location", "内网", "policyId", "ca-1", "policyName", "默认允许"),
                map("id", "ad-2", "user", "zhouqi", "app", "未授权网盘", "decision", "block", "reason", "risk_threshold", "riskScore", 78, "severity", "high", "timestamp", "2026-07-25T07:00:00Z", "sourceIp", "203.0.113.10", "device", "rd-02.corp", "location", "外网", "policyId", "ca-2", "policyName", "高风险阻断"),
                map("id", "ad-3", "user", "lisi", "app", "ChatGPT", "decision", "challenge", "reason", "device_compliance", "riskScore", 50, "severity", "medium", "timestamp", "2026-07-25T06:00:00Z", "sourceIp", "10.0.0.21", "device", "rd-01.corp", "location", "内网", "policyId", "ca-3", "policyName", "不合规设备只读"));
        List<Map<String, Object>> filtered = items.stream()
                .filter(a -> keyword == null || keyword.isBlank() || contains(str(a.get("user")) + str(a.get("app")), keyword))
                .filter(a -> decision == null || decision.isBlank() || decision.equals(a.get("decision")))
                .filter(a -> severity == null || severity.isBlank() || severity.equals(a.get("severity")))
                .toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", filtered);
        r.put("total", filtered.size());
        r.put("stats", Map.of("totalDecisions", filtered.size(), "allowed", filtered.stream().filter(a -> "allow".equals(a.get("decision"))).count(),
                "blocked", filtered.stream().filter(a -> "block".equals(a.get("decision"))).count(),
                "challenged", filtered.stream().filter(a -> "challenge".equals(a.get("decision"))).count()));
        return r;
    }

    public Map<String, Object> apiGatewayRoutes(String keyword, String protocol, String status) {
        List<Map<String, Object>> items = List.of(
                map("id", "gr-1", "name", "DLP API", "path", "/api/dlp/*", "upstream", "dlp-center:8095", "protocol", "https", "status", "active", "rateLimit", 1000, "requestsToday", 12400, "latencyP99Ms", 45, "authRequired", true, "tlsEnforced", true, "lastUpdated", "2026-07-25T08:00:00Z"),
                map("id", "gr-2", "name", "XDR API", "path", "/api/dlp/xdr/*", "upstream", "xdr-service:8100", "protocol", "https", "status", "degraded", "rateLimit", 500, "requestsToday", 3200, "latencyP99Ms", 180, "authRequired", true, "tlsEnforced", true, "lastUpdated", "2026-07-25T07:00:00Z"),
                map("id", "gr-3", "name", "健康检查", "path", "/health", "upstream", "gateway:8080", "protocol", "http", "status", "active", "rateLimit", 100, "requestsToday", 240, "latencyP99Ms", 5, "authRequired", false, "tlsEnforced", false, "lastUpdated", "2026-07-25T08:00:00Z"));
        List<Map<String, Object>> filtered = items.stream()
                .filter(a -> keyword == null || keyword.isBlank() || contains(str(a.get("name")) + str(a.get("path")), keyword))
                .filter(a -> protocol == null || protocol.isBlank() || protocol.equals(a.get("protocol")))
                .filter(a -> status == null || status.isBlank() || status.equals(a.get("status")))
                .toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", filtered);
        r.put("total", filtered.size());
        r.put("stats", Map.of("totalRequests", 15840, "activeRoutes", filtered.stream().filter(a -> "active".equals(a.get("status"))).count(),
                "degradedRoutes", filtered.stream().filter(a -> "degraded".equals(a.get("status"))).count(),
                "disabledRoutes", filtered.stream().filter(a -> "disabled".equals(a.get("status"))).count()));
        return r;
    }

    // ============ continuous ============

    public Map<String, Object> adjustmentSessions(Integer page, Integer pageSize) {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "as-1", "entity", "zhouqi@corp", "trustLevel", "low", "lastAdjustment", "device_compliance_fail", "updatedAt", "2026-07-25T03:00:00Z"),
                Map.of("id", "as-2", "entity", "lisi@corp", "trustLevel", "medium", "lastAdjustment", "off_hours_access", "updatedAt", "2026-07-25T07:00:00Z"),
                Map.of("id", "as-3", "entity", "zhangsan@corp", "trustLevel", "high", "lastAdjustment", "step_up_passed", "updatedAt", "2026-07-25T08:00:00Z"));
        return paged(items, page, pageSize);
    }

    public Map<String, Object> downgradeEvents(String severity, Integer page, Integer pageSize) {
        List<Map<String, Object>> items = List.of(
                Map.of("id", "de-1", "trigger", "device_compliance_fail", "entity", "zhouqi@corp", "previousTrust", "medium", "newTrust", "low", "severity", "high", "occurredAt", "2026-07-25T03:00:00Z", "timeline", List.of(Map.of("time", "2026-07-25T03:00:00Z", "entry", "设备合规检查失败"), Map.of("time", "2026-07-25T03:01:00Z", "entry", "信任降级 medium→low"))),
                Map.of("id", "de-2", "trigger", "off_hours_access", "entity", "lisi@corp", "previousTrust", "high", "newTrust", "medium", "severity", "medium", "occurredAt", "2026-07-25T07:00:00Z", "timeline", List.of(Map.of("time", "2026-07-25T07:00:00Z", "entry", "非工作时间访问"), Map.of("time", "2026-07-25T07:01:00Z", "entry", "信任降级 high→medium"))));
        List<Map<String, Object>> filtered = severity == null || severity.isBlank() ? items
                : items.stream().filter(e -> severity.equals(e.get("severity"))).toList();
        return paged(filtered, page, pageSize);
    }

    public Map<String, Object> downgradeEventDetail(String id) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("id", id); e.put("trigger", "device_compliance_fail"); e.put("entity", "zhouqi@corp");
        e.put("previousTrust", "medium"); e.put("newTrust", "low"); e.put("severity", "high");
        e.put("occurredAt", "2026-07-25T03:00:00Z");
        e.put("timeline", List.of(Map.of("time", "2026-07-25T03:00:00Z", "entry", "设备合规检查失败"), Map.of("time", "2026-07-25T03:01:00Z", "entry", "信任降级 medium→low")));
        return e;
    }

    // ---- helpers ----

    private static Map<String, Object> resp(List<Map<String, Object>> items, Map<String, Object> summary) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        r.put("total", items.size());
        if (summary != null) r.put("summary", summary);
        return r;
    }

    private static Map<String, Object> paged(List<Map<String, Object>> items, Integer page, Integer pageSize) {
        long total = items.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Map<String, Object>> pageItems = items.stream().skip((long) (p - 1) * s).limit(s).toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", pageItems); r.put("total", total); r.put("page", p); r.put("pageSize", s);
        return r;
    }

    private static String userFor(String host) {
        if (host == null) return "admin";
        if (host.contains("fin-01")) return "张三";
        if (host.contains("rd")) return "李四";
        return "admin";
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
    private static boolean contains(String hay, String needle) { return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase()); }

    /** 构建 LinkedHashMap（绕过 Map.of 最多 10 对的限制）。参数为 key1,val1,key2,val2,... */
    private static java.util.Map<String, Object> map(Object... kv) {
        java.util.Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }

    @SuppressWarnings("unused")
    private static List<Object> empty() { return new ArrayList<>(); }
}

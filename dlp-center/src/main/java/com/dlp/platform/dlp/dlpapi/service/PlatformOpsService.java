package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台运维前端服务（对接 apps/web-antd/src/api/dlp/platform.ts 的集成/权限边界/订阅部分）。
 * 租户/Agent 已由 TenantMgmtController/PlatformAgentController 覆盖；本服务覆盖
 * /dlp/platform/integrations、/permission-boundary、/subscription。Agent 列表来自真实 AgentRegistry。
 */
@Service
public class PlatformOpsService {

    private final AgentRegistry agentRegistry;
    private final TenantGuard guard;

    public PlatformOpsService(AgentRegistry agentRegistry, TenantGuard guard) {
        this.agentRegistry = agentRegistry;
        this.guard = guard;
    }

    // ---- integrations ----
    public Map<String, Object> integrations(String type) {
        List<Map<String, Object>> cards = List.of(
                card("int-id-1", "Windows AD", "identity", "/dlp/settings/ldap", "已连接 450 用户", "0 异常"),
                card("int-id-2", "钉钉", "identity", "/dlp/platform/integrations/business", "已连接", "0 异常"),
                card("int-id-3", "阿里云 OSS", "cloud", "/dlp/platform/integrations/cloud", "已连接 3 桶", "1 异常"),
                card("int-id-4", "Splunk SIEM", "siem", "/dlp/settings/siem", "已转发", "0 异常"),
                card("int-id-5", "威胁情报中心", "threat", "/dlp/platform/integrations/threat", "已同步", "0 异常"),
                card("int-id-6", "Jira ITSM", "business", "/dlp/platform/integrations/business", "已连接", "0 异常"));
        List<Map<String, Object>> filtered = type == null || type.isBlank()
                ? cards : cards.stream().filter(c -> type.equals(c.get("category"))).toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("cards", filtered);
        r.put("events", List.of(
                event("Windows AD 同步完成", "identity", "2026-07-25T08:00:00Z", "success"),
                event("阿里云 OSS 桶权限异常", "cloud", "2026-07-25T07:30:00Z", "warning"),
                event("威胁情报更新", "threat", "2026-07-25T06:00:00Z", "success")));
        r.put("items", filtered);
        return r;
    }

    public Map<String, Object> integrationModule(String type) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("type", type);
        r.put("title", moduleTitle(type));
        r.put("description", moduleTitle(type) + " 集成");
        r.put("addButton", "新增集成");
        r.put("keywordPlaceholder", "搜索集成");
        r.put("columns", List.of(
                Map.of("key", "name", "title", "名称", "width", "180"),
                Map.of("key", "status", "title", "状态"),
                Map.of("key", "connected", "title", "连接数"),
                Map.of("key", "updatedAt", "title", "更新时间")));
        r.put("rows", List.of(
                Map.of("id", "row-1", "name", "主集成", "status", "已连接", "connected", "450", "updatedAt", "2026-07-25T08:00:00Z"),
                Map.of("id", "row-2", "name", "备用集成", "status", "未连接", "connected", "0", "updatedAt", "2026-07-20T08:00:00Z")));
        r.put("sync", Map.of("label", "同步", "confirm", "确认同步？"));
        r.put("test", Map.of("label", "测试连接", "confirm", "确认测试？"));
        r.put("actions", List.of("sync", "test", "edit", "delete"));
        r.put("detailPages", List.of());
        return r;
    }

    public Map<String, Object> createIntegration(Map<String, Object> payload) {
        Map<String, Object> r = new LinkedHashMap<>(payload);
        r.put("id", "int-" + System.currentTimeMillis());
        r.put("status", "已连接");
        return r;
    }

    public Map<String, Object> testIntegration(String id) {
        return Map.of("id", id, "success", true, "latencyMs", 12, "message", "连接测试成功");
    }

    public Map<String, Object> syncIntegration(String id) {
        return Map.of("id", id, "success", true, "syncedAt", Instant.now().toString(), "message", "同步完成");
    }

    // ---- permission-boundary ----
    public Map<String, Object> permissionBoundary() {
        String tenantId = guard.currentTenantId();
        List<AgentSummary> agents = agentRegistry.list(tenantId);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("columns", List.of(
                Map.of("key", "subject", "title", "主体"),
                Map.of("key", "scope", "title", "范围"),
                Map.of("key", "capability", "title", "能力"),
                Map.of("key", "boundary", "title", "边界"),
                Map.of("key", "status", "title", "状态")));
        r.put("metrics", List.of(
                metric("受保护终端", String.valueOf(agents.size()), "success"),
                metric("管理员席位", "3 / 5", "success"),
                metric("越权告警(24h)", "0", "success"),
                metric("待审批操作", "2", "warning")));
        r.put("rows", List.of(
                Map.of("id", "pb-1", "subject", "SOC 分析师", "scope", "本租户", "capability", "只读+处置", "boundary", "不可导出", "status", "正常"),
                Map.of("id", "pb-2", "subject", "DLP 管理员", "scope", "本租户", "capability", "策略CRUD", "boundary", "需双人审批", "status", "正常"),
                Map.of("id", "pb-3", "subject", "审计员", "scope", "本租户", "capability", "只读审计", "boundary", "不可修改", "status", "正常")));
        r.put("auditEvents", List.of(
                Map.of("id", "ae-1", "subject", "admin", "operation", "导出告警", "result", "阻断", "time", "2026-07-25T07:00:00Z"),
                Map.of("id", "ae-2", "subject", "李四", "operation", "删除策略", "result", "待审批", "time", "2026-07-25T07:30:00Z")));
        r.put("capabilities", List.of());
        r.put("reviews", List.of(
                Map.of("id", "rv-1", "operation", "删除策略 p-008", "applicant", "李四", "status", "待审批", "time", "2026-07-25T07:30:00Z")));
        r.put("pipeline", List.of(
                Map.of("title", "采集", "detail", "Agent → 接入网关"),
                Map.of("title", "检测", "detail", "策略/规则引擎"),
                Map.of("title", "告警", "detail", "去重/关联/事件化"),
                Map.of("title", "响应", "detail", "SOAR 编排")));
        return r;
    }

    // ---- subscription ----
    public Map<String, Object> subscription(String productKey) {
        Map<String, Object> current = new LinkedHashMap<>();
        current.put("productKey", "security-platform");
        current.put("tenantName", "示例集团");
        current.put("planId", "enterprise");
        current.put("planName", "企业版");
        current.put("status", "active");
        current.put("expiresAt", "2027-01-01T00:00:00Z");
        current.put("autoRenew", true);
        current.put("usagePeriod", "2026-07");
        current.put("renewalHint", "自动续期已开启");

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("current", current);
        r.put("products", List.of(
                Map.of("key", "security-platform", "title", "安全运营平台", "description", "DLP+XDR+UEBA+SOAR+零信任", "icon", "security"),
                Map.of("key", "ai-sre", "title", "AI SRE", "description", "智能运维助手", "icon", "ai")));
        r.put("plans", List.of(
                plan("free", "免费版", "0", "适合试用", "5 终端", "升级", "upgrade", List.of("5 终端", "基础 DLP"), "free"),
                plan("standard", "标准版", "9800/年", "中小企业", "100 终端", "升级", "upgrade", List.of("100 终端", "DLP+XDR"), "standard"),
                plan("enterprise", "企业版", "联系销售", "大型企业", "不限", "当前", "current", List.of("全功能", "不限终端"), "enterprise"),
                plan("private", "私有化", "联系销售", "合规要求", "不限", "咨询", "contact", List.of("私有部署", "专属支持"), "private")));
        r.put("addons", List.of(
                Map.of("id", "addon-1", "name", "AI 证据分析增强", "price", "2000/年", "description", "Milvus 语义检索增强"),
                Map.of("id", "addon-2", "name", "高级威胁情报", "price", "5000/年", "description", "商业情报源接入")));
        r.put("usage", List.of(
                Map.of("key", "endpoints", "label", "终端", "current", agentRegistry.list(guard.currentTenantId()).size(), "limit", 500, "unit", "台", "tone", "success"),
                Map.of("key", "users", "label", "管理员", "current", 12, "limit", 50, "unit", "席", "tone", "success"),
                Map.of("key", "storage", "label", "存储", "current", 1280, "limit", 4096, "unit", "GB", "tone", "success")));
        r.put("activities", List.of(
                activity("act-1", "续期成功", "企业版续期 1 年", "2026-07-01T08:00:00Z", "success"),
                activity("act-2", "购买增值包", "AI 证据分析增强", "2026-06-15T08:00:00Z", "success")));
        return r;
    }

    public Map<String, Object> renewSubscription(String planId) {
        return Map.of("success", true, "expiresAt", "2028-01-01T00:00:00Z");
    }

    public Map<String, Object> purchaseAddon(String addonId) {
        return Map.of("success", true, "addonId", addonId);
    }

    public Map<String, Object> toggleAutoRenew(boolean enabled) {
        return Map.of("success", true, "autoRenew", enabled);
    }

    // ---- helpers ----
    private static Map<String, Object> card(String id, String title, String category, String path, String connected, String abnormal) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("id", id); c.put("title", title); c.put("category", category);
        c.put("path", path); c.put("icon", category); c.put("connected", connected); c.put("abnormal", abnormal);
        return c;
    }

    private static Map<String, Object> event(String detail, String source, String time, String tone) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("detail", detail); e.put("source", source); e.put("time", time); e.put("tone", tone);
        return e;
    }

    private static Map<String, Object> metric(String label, String value, String tone) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("label", label); m.put("value", value); m.put("tone", tone);
        return m;
    }

    private static Map<String, Object> plan(String id, String name, String price, String audience, String endpoints, String cta, String ctaMode, List<String> features, String badge) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", id); p.put("name", name); p.put("price", price); p.put("audience", audience);
        p.put("summary", endpoints + " / " + audience); p.put("cta", cta); p.put("ctaMode", ctaMode);
        p.put("features", features); p.put("productKey", "security-platform");
        if (!"enterprise".equals(id)) p.put("badge", badge);
        return p;
    }

    private static Map<String, Object> activity(String id, String title, String detail, String time, String tone) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("id", id); a.put("title", title); a.put("detail", detail); a.put("time", time); a.put("tone", tone);
        return a;
    }

    private static String moduleTitle(String type) {
        return switch (type == null ? "" : type) {
            case "identity" -> "身份源集成";
            case "cloud" -> "云服务集成";
            case "siem" -> "SIEM 集成";
            case "threat" -> "威胁情报集成";
            case "business" -> "业务系统集成";
            default -> "平台集成";
        };
    }
}

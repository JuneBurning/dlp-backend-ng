package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * {@link PlatformOpsService} 单元测试：mock AgentRegistry（permission-boundary/subscription 依赖真实 Agent 计数）。
 */
@ExtendWith(MockitoExtension.class)
class PlatformOpsServiceTest {

    private static final String TENANT = "t-acme";

    @Mock
    private AgentRegistry agentRegistry;

    private PlatformOpsService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, java.util.UUID.randomUUID().toString()));
        service = new PlatformOpsService(agentRegistry, new TenantGuard(new InMemorySecurityAuditAlerter()));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    // ---- integrations ----

    @Test
    void integrations_noType_returnsAll() {
        Map<String, Object> r = service.integrations(null);
        assertThat((List<?>) r.get("cards")).hasSize(6);
        assertThat((List<?>) r.get("events")).hasSize(3);
    }

    @Test
    void integrations_blankType_returnsAll() {
        assertThat(((List<?>) service.integrations("  ").get("cards"))).hasSize(6);
    }

    @Test
    void integrations_filterByType_filters() {
        Map<String, Object> r = service.integrations("identity");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> cards = (List<Map<String, Object>>) r.get("cards");
        assertThat(cards).isNotEmpty();
        assertThat(cards).allSatisfy(c -> assertThat(c.get("category")).isEqualTo("identity"));
    }

    @Test
    void integrations_unknownType_returnsEmptyCards() {
        Map<String, Object> r = service.integrations("nope");
        assertThat(((List<?>) r.get("cards"))).isEmpty();
    }

    @Test
    void integrationModule_hasColumnsAndRows() {
        Map<String, Object> r = service.integrationModule("identity");
        assertThat(r.get("title")).isEqualTo("身份源集成");
        assertThat((List<?>) r.get("columns")).hasSize(4);
        assertThat((List<?>) r.get("rows")).hasSize(2);
        @SuppressWarnings("unchecked")
        List<Object> actions = (List<Object>) r.get("actions");
        assertThat(actions).contains("sync", "test", "edit", "delete");
    }

    @Test
    void integrationModule_unknownType_defaultTitle() {
        assertThat(service.integrationModule("foobar").get("title")).isEqualTo("平台集成");
    }

    @Test
    void createIntegration_assignsIdAndStatus() {
        Map<String, Object> r = service.createIntegration(Map.of("name", "自定义集成"));
        assertThat(r.get("id")).asString().startsWith("int-");
        assertThat(r.get("status")).isEqualTo("已连接");
        assertThat(r.get("name")).isEqualTo("自定义集成");
    }

    @Test
    void testIntegration_returnsSuccess() {
        Map<String, Object> r = service.testIntegration("int-x");
        assertThat(r).containsEntry("id", "int-x").containsEntry("success", true);
        assertThat(r).containsKey("latencyMs");
    }

    @Test
    void syncIntegration_returnsSuccessWithTimestamp() {
        Map<String, Object> r = service.syncIntegration("int-y");
        assertThat(r).containsEntry("id", "int-y").containsEntry("success", true);
        assertThat(r.get("syncedAt")).isNotNull();
    }

    // ---- permission-boundary ----

    @Test
    void permissionBoundary_reflectsAgentCount() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1"), agent("a2"), agent("a3")));
        Map<String, Object> r = service.permissionBoundary();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> metrics = (List<Map<String, Object>>) r.get("metrics");
        // 受保护终端计数 = agents.size()
        assertThat(metrics.get(0)).containsEntry("label", "受保护终端");
        assertThat(metrics.get(0).get("value")).isEqualTo("3");
        assertThat((List<?>) r.get("rows")).hasSize(3);
        assertThat((List<?>) r.get("pipeline")).hasSize(4);
    }

    @Test
    void permissionBoundary_emptyAgents_zeroCount() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> metrics = (List<Map<String, Object>>)
                service.permissionBoundary().get("metrics");
        assertThat(metrics.get(0).get("value")).isEqualTo("0");
    }

    // ---- subscription ----

    @Test
    void subscription_reflectsAgentCountInUsage() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1"), agent("a2")));
        Map<String, Object> r = service.subscription("security-platform");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> usage = (List<Map<String, Object>>) r.get("usage");
        Map<String, Object> endpoints = usage.stream()
                .filter(u -> "endpoints".equals(u.get("key"))).findFirst().orElseThrow();
        assertThat(endpoints.get("current")).isEqualTo(2);
        assertThat(endpoints.get("limit")).isEqualTo(500);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> plans = (List<Map<String, Object>>) r.get("plans");
        assertThat(plans).hasSize(4);
    }

    @Test
    void renewSubscription_returnsSuccess() {
        Map<String, Object> r = service.renewSubscription("enterprise");
        assertThat(r).containsEntry("success", true);
        assertThat(r.get("expiresAt")).isEqualTo("2028-01-01T00:00:00Z");
    }

    @Test
    void purchaseAddon_returnsAddonId() {
        assertThat(service.purchaseAddon("addon-1"))
                .containsEntry("success", true).containsEntry("addonId", "addon-1");
    }

    @Test
    void toggleAutoRenew_reflectsFlag() {
        assertThat(service.toggleAutoRenew(true)).containsEntry("autoRenew", true);
        assertThat(service.toggleAutoRenew(false)).containsEntry("autoRenew", false);
    }

    private AgentSummary agent(String id) {
        return new AgentSummary(id, TENANT, "host-" + id, "linux", "4.2.1",
                "online", 1, Instant.now(), Instant.now());
    }
}

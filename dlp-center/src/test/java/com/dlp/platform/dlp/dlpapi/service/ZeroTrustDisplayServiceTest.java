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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 零信任展示面服务单元测试。
 * 终端/设备从真实 AgentRegistry 派生；其余为代表性种子数据。
 */
@ExtendWith(MockitoExtension.class)
class ZeroTrustDisplayServiceTest {

    private static final String TENANT = "t-zt";

    @Mock
    private AgentRegistry agentRegistry;

    private TenantGuard guard;
    private ZeroTrustDisplayService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new ZeroTrustDisplayService(agentRegistry, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AgentSummary agent(String id, String host, String status) {
        return new AgentSummary(id, TENANT, host, "Windows", "1.0", status, 1,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-07-25T08:00:00Z"));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items(Map<String, Object> r) {
        return (List<Map<String, Object>>) r.get("items");
    }

    @Test
    void nacTerminals_withAgents_returnsMapped() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a-1", "fin-01.corp", "online"),
                agent("a-2", "rd-01.corp", "offline")));

        Map<String, Object> r = service.nacTerminals(null, null, null);

        assertThat(items(r)).hasSize(2);
        assertThat(items(r).get(0).get("admissionState")).isIn("authenticated", "offline");
    }

    @Test
    void nacTerminals_filterByKeyword() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a-1", "fin-01.corp", "online"),
                agent("a-2", "rd-01.corp", "online")));

        Map<String, Object> r = service.nacTerminals("fin", null, null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("hostname")).isEqualTo("fin-01.corp");
    }

    @Test
    void nacTerminals_emptyAgents_returnsFallbackRow() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());

        Map<String, Object> r = service.nacTerminals(null, null, null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("id")).isEqualTo("nac-1");
    }

    @Test
    void nacOverview_kpisReflectAgentCount() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a-1", "fin-01.corp", "online"),
                agent("a-2", "rd-01.corp", "online")));

        Map<String, Object> r = service.nacOverview();
        Map<String, Object> kpis = (Map<String, Object>) r.get("kpis");
        assertThat(kpis.get("onlineEndpoints")).isEqualTo(2);
        assertThat(kpis.get("totalEndpoints")).isEqualTo(2);
    }

    @Test
    void credentialHealth_summaryCounts() {
        Map<String, Object> r = service.credentialHealth();
        Map<String, Object> summary = (Map<String, Object>) r.get("summary");
        assertThat(summary.get("total")).isEqualTo(3);
        assertThat(summary.get("leaked")).isEqualTo(1);
        assertThat(summary.get("healthy")).isEqualTo(1);
        assertThat(summary.get("expiring")).isEqualTo(1);
    }

    @Test
    void saveConditionalAccessRule_withId_keepsId() {
        Map<String, Object> r = service.saveConditionalAccessRule(
                Map.of("id", "ca-9", "name", "规则X"));
        assertThat(r.get("id")).isEqualTo("ca-9");
        assertThat(r.get("hitCount")).isEqualTo(0);
    }

    @Test
    void saveConditionalAccessRule_withoutId_generatesId() {
        Map<String, Object> r = service.saveConditionalAccessRule(
                Map.of("name", "规则Y"));
        assertThat((String) r.get("id")).startsWith("ca-");
    }

    @Test
    void segmentationPolicies_keywordFilter() {
        Map<String, Object> all = service.segmentationPolicies(null);
        assertThat(items(all)).hasSize(3);

        Map<String, Object> filtered = service.segmentationPolicies("dmz");
        assertThat(items(filtered)).hasSize(1);
        assertThat(items(filtered).get(0).get("sourceSegment")).isEqualTo("dmz");
    }

    @Test
    void discoveredApps_filterByCategory() {
        Map<String, Object> r = service.discoveredApps(null, "storage", null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("name")).isEqualTo("未授权网盘");
    }

    @Test
    void discoveredApps_filterByStatus() {
        Map<String, Object> r = service.discoveredApps(null, null, "approved");
        assertThat(items(r)).hasSize(1);
    }

    @Test
    void downgradeEvents_filterBySeverity() {
        Map<String, Object> all = service.downgradeEvents(null, null, null);
        assertThat(items(all)).hasSize(2);

        Map<String, Object> high = service.downgradeEvents("high", null, null);
        assertThat(items(high)).hasSize(1);
        assertThat(items(high).get(0).get("id")).isEqualTo("de-1");
    }

    @Test
    void downgradeEvents_pagination() {
        Map<String, Object> r = service.downgradeEvents(null, 1, 1);
        assertThat(items(r)).hasSize(1);
        assertThat(r.get("total")).isEqualTo(2L);
    }

    @Test
    void nacTerminalDetail_returnsId() {
        Map<String, Object> r = service.nacTerminalDetail("x-1");
        assertThat(r.get("id")).isEqualTo("x-1");
        assertThat(r.get("compliance")).isEqualTo("pass");
    }

    @Test
    void flowDetail_returnsId() {
        Map<String, Object> r = service.flowDetail("f-1");
        assertThat(r.get("id")).isEqualTo("f-1");
        assertThat(r.get("verdict")).isEqualTo("allowed");
    }
}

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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AntivirusService 单元测试。AgentRegistry mock；TenantGuard 真实。
 * 覆盖 bootstrap（空/带 agent）、action 分支、savePolicy/publishPolicy。
 */
@ExtendWith(MockitoExtension.class)
class AntivirusServiceTest {

    private static final String TENANT = "t1";

    @Mock
    private AgentRegistry agentRegistry;

    private TenantGuard guard;
    private AntivirusService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req-1"));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new AntivirusService(agentRegistry, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AgentSummary agent(String id, String host, String status) {
        return new AgentSummary(id, TENANT, host, "Windows 11", "3.2.1",
                status, 1, Instant.now(), Instant.now());
    }

    @Test
    void bootstrap_emptyAgents_returnsPlaceholderEndpoint() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());
        Map<String, Object> r = service.bootstrap();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> endpoints = (List<Map<String, Object>>) r.get("endpoints");
        assertThat(endpoints).hasSize(1);
        Map<String, Object> stats = (Map<String, Object>) r.get("stats");
        assertThat(stats.get("total")).isEqualTo(1);
        assertThat(stats.get("protectionRate")).isEqualTo(100.0);
        assertThat(stats.get("protected")).isEqualTo(1L);
    }

    @Test
    void bootstrap_withAgents_returnsEndpointsAndStats() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "fin-01", "online"),
                agent("a2", "rd-01", "offline")));
        Map<String, Object> r = service.bootstrap();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> endpoints = (List<Map<String, Object>>) r.get("endpoints");
        assertThat(endpoints).hasSize(2);
        // 第二个 agent offline → endpoint status = offline
        assertThat(endpoints.get(1).get("status")).isEqualTo("offline");
        Map<String, Object> stats = (Map<String, Object>) r.get("stats");
        assertThat(stats.get("total")).isEqualTo(2);
        assertThat(stats.get("offline")).isEqualTo(1L);
        // threats/scanTasks 等种子数据非空
        assertThat((List<?>) r.get("threats")).isNotEmpty();
        assertThat((List<?>) r.get("scanTasks")).isNotEmpty();
    }

    @Test
    void bootstrap_queriesCurrentTenant() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());
        service.bootstrap();
        verify(agentRegistry).list(TENANT);
    }

    @Test
    void action_scan_returnsMessageWithScanType() {
        Map<String, Object> r = service.action("scan", null, "full", null);
        assertThat(r.get("message")).asString().contains("full");
    }

    @Test
    void action_scan_nullScanType_defaultsToQuick() {
        Map<String, Object> r = service.action("scan", null, null, null);
        assertThat(r.get("message")).asString().contains("quick");
    }

    @Test
    void action_isolateHost_usesTarget() {
        Map<String, Object> r = service.action("isolate", "host-1", null, null);
        assertThat(r.get("message")).asString().contains("host-1");
    }

    @Test
    void action_isolateHost_aliasWorks() {
        Map<String, Object> r = service.action("isolate_host", "host-2", null, null);
        assertThat(r.get("message")).asString().contains("host-2");
    }

    @Test
    void action_quarantine_joinsIds() {
        Map<String, Object> r = service.action("quarantine", null, null, List.of("f1", "f2"));
        assertThat(r.get("message")).asString().contains("f1").contains("f2");
    }

    @Test
    void action_unknown_returnsGenericMessage() {
        Map<String, Object> r = service.action("custom", null, null, null);
        assertThat(r.get("message")).asString().contains("custom");
    }

    @Test
    void savePolicy_null_returnsEmptyPolicy() {
        Map<String, Object> r = service.savePolicy(null);
        assertThat(r.get("policy")).isEqualTo(Map.of());
        assertThat(r.get("message")).asString().contains("保存");
    }

    @Test
    void savePolicy_echoesPolicy() {
        Map<String, Object> r = service.savePolicy(Map.of("name", "p"));
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("name")).isEqualTo("p");
    }

    @Test
    void publishPolicy_bumpsVersionAndMarksPublished() {
        Map<String, Object> r = service.publishPolicy(Map.of("version", "1.0"));
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("version")).isEqualTo("1.1");
        assertThat(p.get("status")).isEqualTo("published");
        assertThat(p.get("lastPublishedAt")).isNotNull();
    }

    @Test
    void publishPolicy_null_defaultsVersionBumped() {
        Map<String, Object> r = service.publishPolicy(null);
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("version")).isEqualTo("1.1");
    }
}

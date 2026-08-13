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
 * HidsService 单元测试。AgentRegistry mock；TenantGuard 真实。
 * 覆盖 bootstrap、detail（命中/未命中）、savePolicy/publishPolicy/clonePolicy、action 分支。
 */
@ExtendWith(MockitoExtension.class)
class HidsServiceTest {

    private static final String TENANT = "t1";

    @Mock
    private AgentRegistry agentRegistry;

    private TenantGuard guard;
    private HidsService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req-1"));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new HidsService(agentRegistry, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AgentSummary agent(String id, String host, String status) {
        return new AgentSummary(id, TENANT, host, "Linux", "4.2.1",
                status, 1, Instant.now(), Instant.now());
    }

    @Test
    void bootstrap_emptyAgents_returnsPlaceholderAgent() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());
        Map<String, Object> r = service.bootstrap();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> agents = (List<Map<String, Object>>) r.get("agents");
        assertThat(agents).hasSize(1);
        Map<String, Object> summary = (Map<String, Object>) r.get("summary");
        assertThat(summary.get("protectedHosts")).isEqualTo(1);
    }

    @Test
    void bootstrap_withAgents_returnsAgentsList() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "fin-01", "online"),
                agent("a2", "rd-02", "online")));
        Map<String, Object> r = service.bootstrap();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> agents = (List<Map<String, Object>>) r.get("agents");
        assertThat(agents).hasSize(2);
        // idx=1 → status degraded
        assertThat(agents.get(1).get("status")).isEqualTo("degraded");
        assertThat(agents.get(0).get("status")).isEqualTo("healthy");
    }

    @Test
    void bootstrap_offlineAgent_statusOffline() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "fin-01", "offline")));
        Map<String, Object> r = service.bootstrap();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> agents = (List<Map<String, Object>>) r.get("agents");
        assertThat(agents.get(0).get("status")).isEqualTo("offline");
    }

    @Test
    void detail_matchingId_returnsDetection() {
        Map<String, Object> r = service.detail("hd-2");
        @SuppressWarnings("unchecked")
        Map<String, Object> det = (Map<String, Object>) r.get("detection");
        assertThat(det.get("id")).isEqualTo("hd-2");
        assertThat(det.get("title")).asString().contains("注册表");
    }

    @Test
    void detail_unknownId_returnsFirstDetection() {
        Map<String, Object> r = service.detail("does-not-exist");
        @SuppressWarnings("unchecked")
        Map<String, Object> det = (Map<String, Object>) r.get("detection");
        assertThat(det.get("id")).isEqualTo("hd-1");
    }

    @Test
    void detail_includesHostProfileAndTimeline() {
        Map<String, Object> r = service.detail("hd-1");
        assertThat(r.get("hostProfile")).isNotNull();
        assertThat(r.get("timeline")).isNotNull();
        assertThat(r.get("evidenceBlocks")).isNotNull();
        assertThat(r.get("responsePlan")).isNotNull();
    }

    @Test
    void savePolicy_null_returnsEmptyPolicy() {
        Map<String, Object> r = service.savePolicy(null);
        assertThat(r.get("policy")).isEqualTo(Map.of());
    }

    @Test
    void publishPolicy_bumpsVersion() {
        Map<String, Object> r = service.publishPolicy(Map.of("version", "2.0"));
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("version")).isEqualTo("2.1");
        assertThat(p.get("status")).isEqualTo("published");
    }

    @Test
    void publishPolicy_null_defaultsVersion() {
        Map<String, Object> r = service.publishPolicy(null);
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("version")).isEqualTo("1.1");
    }

    @Test
    void clonePolicy_setsDraftStatusAndName() {
        Map<String, Object> r = service.clonePolicy("p1", "my-clone");
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("id")).asString().contains("p1");
        assertThat(p.get("status")).isEqualTo("draft");
        assertThat(p.get("name")).isEqualTo("my-clone");
    }

    @Test
    void clonePolicy_nullName_defaultsToClone() {
        Map<String, Object> r = service.clonePolicy("p2", null);
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("name")).isEqualTo("克隆策略");
    }

    @Test
    void action_isolate_returnsMessageWithTarget() {
        Map<String, Object> r = service.action("isolate", "host-1", null);
        assertThat(r.get("message")).asString().contains("host-1");
    }

    @Test
    void action_hunt_usesType() {
        Map<String, Object> r = service.action("hunt", null, "T1059");
        assertThat(r.get("message")).asString().contains("T1059");
    }

    @Test
    void action_liveQuery_aliasWorks() {
        Map<String, Object> r = service.action("live_query", "host-2", null);
        assertThat(r.get("message")).asString().contains("host-2");
    }

    @Test
    void action_unknown_returnsGeneric() {
        Map<String, Object> r = service.action("custom", null, null);
        assertThat(r.get("message")).asString().contains("custom");
    }
}

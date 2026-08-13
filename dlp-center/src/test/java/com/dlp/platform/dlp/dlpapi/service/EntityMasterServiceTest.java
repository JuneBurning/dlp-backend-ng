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
 * 被保护实体主数据服务单元测试。
 * 主数据为种子；设备终端从 AgentRegistry 派生；关联内存态。
 */
@ExtendWith(MockitoExtension.class)
class EntityMasterServiceTest {

    private static final String TENANT = "t-entity";

    @Mock
    private AgentRegistry agentRegistry;

    private TenantGuard guard;
    private EntityMasterService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new EntityMasterService(agentRegistry, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AgentSummary agent(String id, String host, String status) {
        return new AgentSummary(id, TENANT, host, "Windows", "1.0", status, 1,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-07-25T08:00:00Z"));
    }

    @Test
    void stats_reflectsAgentsAndSeedData() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a-1", "fin-01.corp", "online"),
                agent("a-2", "rd-01.corp", null)));

        Map<String, Object> s = service.stats();

        assertThat(s.get("identityCount")).isEqualTo(5);
        assertThat(s.get("deviceCount")).isEqualTo(2L);
        assertThat(s.get("accountCount")).isEqualTo(6);
        assertThat(s.get("unmanagedDeviceCount")).isEqualTo(1L);
        assertThat(s.get("pendingLinkCount")).isEqualTo(3L);
    }

    @Test
    void identities_filterByKeyword() {
        Map<String, Object> r = service.identities("张", null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("displayName")).isEqualTo("张三");
    }

    @Test
    void identities_filterByStatus() {
        Map<String, Object> r = service.identities(null, "left");
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("displayName")).isEqualTo("赵六");
    }

    @Test
    void identities_noFilter_returnsAll() {
        Map<String, Object> r = service.identities(null, null);
        assertThat(items(r)).hasSize(5);
        assertThat(r.get("total")).isEqualTo(5);
    }

    @Test
    void devices_derivedFromAgentRegistry() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a-1", "fin-01.corp", "online")));

        Map<String, Object> r = service.devices(null, null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("hostname")).isEqualTo("fin-01.corp");
        assertThat(items(r).get(0).get("agentStatus")).isEqualTo("online");
    }

    @Test
    void devices_filterByKeyword() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a-1", "fin-01.corp", "online"),
                agent("a-2", "rd-01.corp", "online")));

        Map<String, Object> r = service.devices("rd", null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("hostname")).isEqualTo("rd-01.corp");
    }

    @Test
    void devices_emptyAgents_returnsFallbackRow() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());

        Map<String, Object> r = service.devices(null, null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("id")).isEqualTo("dev-1");
    }

    @Test
    void accounts_filterByType() {
        Map<String, Object> r = service.accounts(null, "aksk");
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("principal")).isEqualTo("AKIA****1234");
    }

    @Test
    void accounts_filterByKeyword() {
        Map<String, Object> r = service.accounts("db_admin", null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("type")).isEqualTo("db");
    }

    @Test
    void links_filterConfirmed() {
        Map<String, Object> confirmed = service.links("true");
        assertThat(items(confirmed)).hasSize(1);
        assertThat(items(confirmed).get(0).get("id")).isEqualTo("ln-2");

        Map<String, Object> unconfirmed = service.links("false");
        assertThat(items(unconfirmed)).hasSize(3);
    }

    @Test
    void confirmLink_existing_setsConfirmed() {
        Map<String, Object> r = service.confirmLink("ln-3");
        assertThat(r.get("id")).isEqualTo("ln-3");
        assertThat(r.get("confirmed")).isEqualTo(true);

        Map<String, Object> links = service.links("true");
        assertThat(items(links)).hasSize(2);
    }

    @Test
    void confirmLink_notFound_returnsFalse() {
        Map<String, Object> r = service.confirmLink("missing");
        assertThat(r.get("id")).isEqualTo("missing");
        assertThat(r.get("confirmed")).isEqualTo(false);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items(Map<String, Object> r) {
        return (List<Map<String, Object>>) r.get("items");
    }
}

package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.AssetApi;
import com.dlp.platform.dlp.dlpapi.repository.AppControlPolicyEntity;
import com.dlp.platform.dlp.dlpapi.repository.AppControlPolicyJpaRepository;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 资产服务单元测试（应用管控策略 CRUD + Agent 派生资产列表）。
 * 纯单元：mock JPA 仓储与 AgentRegistry，真 TenantGuard + 内存审计告警器。
 */
@ExtendWith(MockitoExtension.class)
class AssetServiceTest {

    private static final String TENANT = "t-assets";

    @Mock
    private AppControlPolicyJpaRepository policyRepo;
    @Mock
    private AgentRegistry agentRegistry;

    private TenantGuard guard;
    private AssetService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new AssetService(policyRepo, agentRegistry, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AgentSummary agent(String id, String host, String platform, String status) {
        return new AgentSummary(id, TENANT, host, platform, "1.2.0", status, 1,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-03-10T08:00:00Z"));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items(Map<String, Object> result) {
        return (List<Map<String, Object>>) result.get("items");
    }

    @Test
    void list_returnsAgentsAndStats() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a-1", "host-fin-01", "Windows", "online"),
                agent("a-2", "host-rd-02", "Linux", "offline")));

        Map<String, Object> r = service.list(null, null, null, null, null, null);

        assertThat(items(r)).hasSize(2);
        Map<String, Object> stats = (Map<String, Object>) r.get("stats");
        assertThat(stats.get("total")).isEqualTo(2);
        assertThat(stats.get("online")).isEqualTo(1L);
        assertThat(stats.get("offline")).isEqualTo(1L);
        assertThat(stats.get("quarantined")).isEqualTo(0L);
        Map<String, Long> byOs = (Map<String, Long>) stats.get("byOs");
        assertThat(byOs.get("windows")).isEqualTo(1L);
        assertThat(byOs.get("linux")).isEqualTo(1L);
    }

    @Test
    void list_filtersByKeyword() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a-1", "host-fin-01", "Windows", "online"),
                agent("a-2", "host-rd-02", "Linux", "offline")));

        Map<String, Object> r = service.list(null, "fin", null, null, null, null);

        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("hostname")).isEqualTo("host-fin-01");
    }

    @Test
    void list_filtersByStatus() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a-1", "host-fin-01", "Windows", "online"),
                agent("a-2", "host-rd-02", "Linux", "offline")));

        Map<String, Object> r = service.list(null, null, null, null, "online", null);

        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("status")).isEqualTo("online");
    }

    @Test
    void list_emptyAgents_returnsEmpty() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());

        Map<String, Object> r = service.list(null, null, null, null, null, null);

        assertThat(items(r)).isEmpty();
        assertThat(((Map<String, Object>) r.get("stats")).get("total")).isEqualTo(0);
    }

    @Test
    void list_usesContextTenantId() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());

        service.list(null, null, null, null, null, null);

        verify(agentRegistry).list(TENANT);
    }

    @Test
    void appControlPolicies_returnsAllAndKeywordFilter() {
        AppControlPolicyEntity p1 = policyEntity("p-1", "Chrome", "monitor");
        AppControlPolicyEntity p2 = policyEntity("p-2", "TeamViewer", "block");
        when(policyRepo.findByTenantId(TENANT)).thenReturn(List.of(p1, p2));

        Map<String, Object> all = service.appControlPolicies(null, null);
        assertThat(items(all)).hasSize(2);

        Map<String, Object> filtered = service.appControlPolicies(null, "team");
        assertThat(items(filtered)).hasSize(1);
        assertThat(items(filtered).get(0).get("appName")).isEqualTo("TeamViewer");
    }

    @Test
    void createAppControlPolicy_nullPayload_rejected() {
        assertThatThrownBy(() -> service.createAppControlPolicy(null))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
        verify(policyRepo, never()).save(any());
    }

    @Test
    void createAppControlPolicy_nullAppName_rejected() {
        assertThatThrownBy(() -> service.createAppControlPolicy(
                new AssetApi.CreateAppControlPolicyPayload("monitor", null, "host-1", "r")))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
    }

    @Test
    void createAppControlPolicy_happy_savesAndReturnsId() {
        AssetApi.CreateAppControlPolicyPayload payload =
                new AssetApi.CreateAppControlPolicyPayload(null, "Slack", "host-1", "未授权");

        Map<String, Object> r = service.createAppControlPolicy(payload);

        assertThat(r.get("success")).isEqualTo(true);
        assertThat(r.get("id")).isNotNull();
        verify(policyRepo).save(any(AppControlPolicyEntity.class));
    }

    @Test
    void softwareCatalog_returnsStaticItems() {
        Map<String, Object> r = service.softwareCatalog(null, null);
        assertThat(items(r)).hasSize(4);
    }

    @Test
    void assetContext_returnsStaticFields() {
        Map<String, Object> r = service.assetContext("a-1");
        assertThat(r.get("coverage")).isEqualTo("92%");
        assertThat(r.get("unauthorizedCount")).isEqualTo(2);
        assertThat((List<?>) r.get("installedApps")).hasSize(2);
    }

    private AppControlPolicyEntity policyEntity(String id, String appName, String action) {
        AppControlPolicyEntity e = new AppControlPolicyEntity();
        e.setId(id);
        e.setTenantId(TENANT);
        e.setAppName(appName);
        e.setAction(action);
        e.setEndpoint("host-1");
        e.setRiskLevel("high");
        e.setStatus("active");
        e.setUser("admin");
        e.setCreatedAt(Instant.now());
        return e;
    }
}

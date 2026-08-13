package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.storage.InMemoryTimeSeriesStore;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DashboardApi.AlertDistributionItem;
import com.dlp.platform.dlp.dlpapi.api.DashboardApi.AlertTrendItem;
import com.dlp.platform.dlp.dlpapi.api.DashboardApi.DashboardStats;
import com.dlp.platform.dlp.dlpapi.api.DashboardApi.SystemHealth;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.IncidentEntity;
import com.dlp.platform.dlp.dlpapi.repository.IncidentJpaRepository;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;

/**
 * 仪表盘服务单元测试（TimeSeriesStore 真实；AlertService/IncidentJpaRepository/
 * AgentRegistry/TimeSeriesAlertBackfiller mock；TenantGuard 真实）。
 */
@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    private static final String TENANT = "t1";

    @Mock
    AlertService alertService;
    @Mock
    IncidentJpaRepository incidentRepo;
    @Mock
    AgentRegistry agentRegistry;
    @Mock
    TimeSeriesAlertBackfiller backfiller;

    private TimeSeriesStore timeSeriesStore;
    private TenantGuard guard;
    private DashboardService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req"));
        timeSeriesStore = new InMemoryTimeSeriesStore();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new DashboardService(alertService, incidentRepo, agentRegistry, timeSeriesStore, backfiller, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AlertEntity alert(String id, String severity) {
        AlertEntity a = new AlertEntity();
        a.setId(id);
        a.setTenantId(TENANT);
        a.setSeverity(severity);
        a.setTime(Instant.now());
        return a;
    }

    private AgentSummary agent(String id, String status) {
        return new AgentSummary(id, TENANT, "host-" + id, "linux", "1.0", status, 1, null, null);
    }

    private IncidentEntity incident(String status) {
        IncidentEntity e = new IncidentEntity();
        e.setId("inc-1");
        e.setTenantId(TENANT);
        e.setTitle("case");
        e.setSeverity("high");
        e.setStatus(status);
        e.setAlertCount(1);
        e.setCreatedAt(Instant.now());
        e.setUpdatedAt(Instant.now());
        return e;
    }

    @Test
    void stats_fallbackFromAlerts_whenStoreEmpty() {
        when(alertService.allForTenant()).thenReturn(List.of(alert("a1", "critical"), alert("a2", "medium")));
        when(incidentRepo.findByTenantId(TENANT)).thenReturn(List.of(incident("open"), incident("closed")));
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("ag1", "online"), agent("ag2", "offline")));

        DashboardStats stats = service.stats();

        // criticalAlerts from fallback (1 critical), activeIncidents (1 open), agents total=2 offline=1
        assertThat(stats.criticalAlerts()).isEqualTo(1L);
        assertThat(stats.activeIncidents()).isEqualTo(1L);
        assertThat(stats.protectedEndpoints()).isEqualTo(2L);
        assertThat(stats.offlineEndpoints()).isEqualTo(1L);
    }

    @Test
    void stats_fromTimeSeriesStore_whenPopulated() {
        timeSeriesStore.write(TENANT, "alerts", Map.of("severity", "critical"), Instant.now());
        when(incidentRepo.findByTenantId(TENANT)).thenReturn(List.of());

        DashboardStats stats = service.stats();

        // criticalAlerts from store (1) — no fallback to alertService
        assertThat(stats.criticalAlerts()).isEqualTo(1L);
        assertThat(stats.activeIncidents()).isZero();
    }

    @Test
    void alertDistribution_fallbackFromAlerts_whenStoreEmpty() {
        when(alertService.allForTenant()).thenReturn(
                List.of(alert("a1", "critical"), alert("a2", "medium")));

        List<AlertDistributionItem> items = service.alertDistribution();

        assertThat(items).extracting(AlertDistributionItem::category)
                .containsExactly("critical", "high", "medium", "low");
        AlertDistributionItem critical = items.get(0);
        assertThat(critical.count()).isEqualTo(1L);
        assertThat(critical.percent()).isEqualTo(50.0);
        AlertDistributionItem medium = items.get(2);
        assertThat(medium.count()).isEqualTo(1L);
        assertThat(medium.percent()).isEqualTo(50.0);
    }

    @Test
    void alertDistribution_fromStore_whenPopulated() {
        timeSeriesStore.write(TENANT, "alerts", Map.of("severity", "critical"), Instant.now());
        timeSeriesStore.write(TENANT, "alerts", Map.of("severity", "critical"), Instant.now());
        timeSeriesStore.write(TENANT, "alerts", Map.of("severity", "low"), Instant.now());

        List<AlertDistributionItem> items = service.alertDistribution();

        AlertDistributionItem critical = items.stream().filter(i -> i.category().equals("critical")).findFirst().orElseThrow();
        assertThat(critical.count()).isEqualTo(2L);
        assertThat(critical.percent()).isEqualTo(66.67);
    }

    @Test
    void alertTrend_fallbackFromAlerts_whenStoreEmpty() {
        when(alertService.allForTenant()).thenReturn(
                List.of(alert("a1", "critical"), alert("a2", "medium")));

        List<AlertTrendItem> items = service.alertTrend(7);

        assertThat(items).hasSize(7);
        // last item is today → both alerts land on today
        AlertTrendItem today = items.get(items.size() - 1);
        assertThat(today.critical()).isEqualTo(1L);
        assertThat(today.medium()).isEqualTo(1L);
    }

    @Test
    void alertTrend_fromStore_whenPopulated() {
        ZoneId zone = ZoneId.of("UTC");
        LocalDate today = LocalDate.now(zone);
        Instant ts = today.atStartOfDay(zone).toInstant();
        timeSeriesStore.write(TENANT, "alerts", Map.of("severity", "critical"), ts);
        timeSeriesStore.write(TENANT, "alerts", Map.of("severity", "medium"), ts);
        timeSeriesStore.write(TENANT, "alerts", Map.of("severity", "medium"), ts);

        List<AlertTrendItem> items = service.alertTrend(7);

        assertThat(items).hasSize(7);
        AlertTrendItem todayItem = items.get(items.size() - 1);
        assertThat(todayItem.critical()).isEqualTo(1L);
        assertThat(todayItem.medium()).isEqualTo(2L);
    }

    @Test
    void alertTrend_capsAt90Days() {
        when(alertService.allForTenant()).thenReturn(List.of());
        List<AlertTrendItem> items = service.alertTrend(200);
        assertThat(items).hasSize(90);
    }

    @Test
    void alertTrend_defaultDaysIs7_whenNullOrNonPositive() {
        when(alertService.allForTenant()).thenReturn(List.of());
        assertThat(service.alertTrend(null)).hasSize(7);
        assertThat(service.alertTrend(0)).hasSize(7);
        assertThat(service.alertTrend(-5)).hasSize(7);
    }

    @Test
    void systemHealth_computesOnlineRate() {
        when(agentRegistry.list(TENANT)).thenReturn(
                List.of(agent("ag1", "online"), agent("ag2", "online"), agent("ag3", "offline")));

        SystemHealth health = service.systemHealth();

        assertThat(health.agentOnlineRate()).isEqualTo(66.67);
        assertThat(health.ruleEngineLoad()).isZero();
        assertThat(health.aiInferenceLatency()).isZero();
    }

    @Test
    void systemHealth_emptyAgents_returnsFullOnline() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());
        SystemHealth health = service.systemHealth();
        assertThat(health.agentOnlineRate()).isEqualTo(100.0);
    }
}

package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.storage.InMemoryTimeSeriesStore;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 告警时序回填器单元测试（TimeSeriesStore 真实；AlertJpaRepository mock）。
 */
@ExtendWith(MockitoExtension.class)
class TimeSeriesAlertBackfillerTest {

    private static final String TENANT = "t-default";

    @Mock
    AlertJpaRepository alertRepo;

    private TimeSeriesStore timeSeriesStore;
    private TimeSeriesAlertBackfiller backfiller;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req"));
        timeSeriesStore = new InMemoryTimeSeriesStore();
        backfiller = new TimeSeriesAlertBackfiller(timeSeriesStore, alertRepo);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AlertEntity alert(String id, String severity, String source) {
        AlertEntity a = new AlertEntity();
        a.setId(id);
        a.setTenantId(TENANT);
        a.setSeverity(severity);
        a.setSource(source);
        a.setRuleId("rule-" + id);
        a.setTime(Instant.parse("2024-01-01T00:00:00Z"));
        a.setCreatedAt(Instant.parse("2024-01-01T00:00:01Z"));
        return a;
    }

    @Test
    void ensurePopulated_blankTenant_isNoOp() {
        backfiller.ensurePopulated("  ");
        assertThat(timeSeriesStore.count(TENANT, "alerts")).isZero();
        verify(alertRepo, never()).findByTenantId(any());
    }

    @Test
    void ensurePopulated_nullTenant_isNoOp() {
        backfiller.ensurePopulated(null);
        assertThat(timeSeriesStore.count(TENANT, "alerts")).isZero();
    }

    @Test
    void ensurePopulated_alreadyPopulated_isNoOp() {
        timeSeriesStore.write(TENANT, "alerts", Map.of("severity", "critical"), Instant.now());

        backfiller.ensurePopulated(TENANT);

        // No new points written beyond the one already present; alertRepo never queried.
        assertThat(timeSeriesStore.count(TENANT, "alerts")).isEqualTo(1L);
        verify(alertRepo, never()).findByTenantId(any());
    }

    @Test
    void ensurePopulated_noAlerts_isNoOp() {
        when(alertRepo.findByTenantId(TENANT)).thenReturn(List.of());

        backfiller.ensurePopulated(TENANT);

        assertThat(timeSeriesStore.count(TENANT, "alerts")).isZero();
    }

    @Test
    void ensurePopulated_happy_backfillsAllAlerts() {
        AlertEntity a1 = alert("a1", "critical", "endpoint");
        AlertEntity a2 = alert("a2", "medium", "gateway");
        when(alertRepo.findByTenantId(TENANT)).thenReturn(List.of(a1, a2));

        backfiller.ensurePopulated(TENANT);

        assertThat(timeSeriesStore.count(TENANT, "alerts")).isEqualTo(2L);
        // Verify dimension aggregation picks up severity
        Map<String, Long> bySeverity = timeSeriesStore.countByDimension(TENANT, "alerts", "severity", null, null);
        assertThat(bySeverity).containsEntry("critical", 1L).containsEntry("medium", 1L);
    }

    @Test
    void ensurePopulated_idempotent_secondCallIsNoOp() {
        AlertEntity a1 = alert("a1", "critical", "endpoint");
        when(alertRepo.findByTenantId(TENANT)).thenReturn(List.of(a1));

        backfiller.ensurePopulated(TENANT);
        assertThat(timeSeriesStore.count(TENANT, "alerts")).isEqualTo(1L);

        // Second call: store already populated → skip
        backfiller.ensurePopulated(TENANT);
        assertThat(timeSeriesStore.count(TENANT, "alerts")).isEqualTo(1L);
    }

    @Test
    void ensurePopulated_usesCreatedAtWhenTimeMissing() {
        AlertEntity a = alert("a1", "high", "endpoint");
        a.setTime(null); // fall back to createdAt
        when(alertRepo.findByTenantId(TENANT)).thenReturn(List.of(a));

        backfiller.ensurePopulated(TENANT);

        assertThat(timeSeriesStore.count(TENANT, "alerts")).isEqualTo(1L);
    }

    @Test
    void ensurePopulated_fallsBackToNowWhenNoTimestamps() {
        AlertEntity a = alert("a1", "high", "endpoint");
        a.setTime(null);
        a.setCreatedAt(null);
        when(alertRepo.findByTenantId(TENANT)).thenReturn(List.of(a));

        backfiller.ensurePopulated(TENANT);

        assertThat(timeSeriesStore.count(TENANT, "alerts")).isEqualTo(1L);
    }

    @Test
    void run_backfillsDefaultTenant() {
        when(alertRepo.findByTenantId(TENANT)).thenReturn(List.of(alert("a1", "high", "endpoint")));

        backfiller.run(new DefaultApplicationArguments());

        assertThat(timeSeriesStore.count(TENANT, "alerts")).isEqualTo(1L);
    }

    @Test
    void run_swallowsExceptionAndDoesNotPropagate() {
        // timeSeriesStore is real and will succeed; verify run completes without throwing
        // even when alertRepo throws (simulating middleware-down startup).
        when(alertRepo.findByTenantId(TENANT)).thenThrow(new RuntimeException("db down"));

        backfiller.run(new DefaultApplicationArguments());

        assertThat(timeSeriesStore.count(TENANT, "alerts")).isZero();
    }
}

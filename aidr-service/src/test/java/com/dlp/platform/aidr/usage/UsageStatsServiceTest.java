package com.dlp.platform.aidr.usage;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link UsageStatsService} + {@link InMemoryUsageStore} 单测（design.md §3.10 用量统计）。
 */
class UsageStatsServiceTest {

    private static final String TENANT = "t1";
    private InMemoryUsageStore store;
    private UsageStatsService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        store = new InMemoryUsageStore();
        service = new UsageStatsService(store, new TenantGuard(new InMemorySecurityAuditAlerter()));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @Test
    void aggregate_empty_returnsZeros() {
        UsageStats s = service.aggregate(null, null);
        assertThat(s.total()).isZero();
        assertThat(s.blocked()).isZero();
        assertThat(s.highRisk()).isZero();
        assertThat(s.distinctUsers()).isZero();
    }

    @Test
    void recordThenAggregate_countsAndDistinctUsers() {
        service.record(new UsageRecordRequest("app1", "u1", false, false));
        service.record(new UsageRecordRequest("app1", "u2", true, false));
        service.record(new UsageRecordRequest("app1", "u1", false, true));
        // 其他租户的事件不计入
        store.record(new UsageEvent("other", "app1", "x", false, false, Instant.now()));

        UsageStats s = service.aggregate(null, null);
        assertThat(s.total()).isEqualTo(3);
        assertThat(s.blocked()).isEqualTo(1);
        assertThat(s.highRisk()).isEqualTo(1);
        assertThat(s.distinctUsers()).isEqualTo(2); // u1, u2
    }

    @Test
    void aggregate_timeRange_filters() {
        Instant now = Instant.now();
        Instant from = now.minus(1, ChronoUnit.HOURS);
        Instant to = now.plus(1, ChronoUnit.HOURS);
        // 旧事件（区间外）
        store.record(new UsageEvent(TENANT, "app1", "u1", false, false, now.minus(2, ChronoUnit.DAYS)));
        // 区间内
        service.record(new UsageRecordRequest("app1", "u1", false, false));

        UsageStats s = service.aggregate(from, to);
        assertThat(s.total()).isEqualTo(1); // 仅区间内
    }
}

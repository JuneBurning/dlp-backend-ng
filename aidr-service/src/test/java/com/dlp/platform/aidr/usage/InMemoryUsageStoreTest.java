package com.dlp.platform.aidr.usage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InMemoryUsageStore} 单测：record/aggregate/租户隔离/时间范围/clear。
 */
class InMemoryUsageStoreTest {

    private InMemoryUsageStore store;

    @BeforeEach
    void setup() {
        store = new InMemoryUsageStore();
    }

    private UsageEvent event(String tenant, String app, String user, boolean blocked, boolean highRisk, Instant ts) {
        return new UsageEvent(tenant, app, user, blocked, highRisk, ts);
    }

    @Test
    void aggregate_empty_returnsAllZeros() {
        UsageStats s = store.aggregate("t1", null, null);
        assertThat(s.total()).isZero();
        assertThat(s.blocked()).isZero();
        assertThat(s.highRisk()).isZero();
        assertThat(s.distinctUsers()).isZero();
    }

    @Test
    void aggregate_unknownTenant_returnsZeros() {
        store.record(event("t1", "app1", "u1", false, false, Instant.now()));

        UsageStats s = store.aggregate("t2", null, null);
        assertThat(s.total()).isZero();
    }

    @Test
    void record_thenAggregate_countsTotal() {
        store.record(event("t1", "app1", "u1", false, false, Instant.now()));
        store.record(event("t1", "app1", "u2", true, false, Instant.now()));
        store.record(event("t1", "app1", "u3", false, true, Instant.now()));

        UsageStats s = store.aggregate("t1", null, null);
        assertThat(s.total()).isEqualTo(3);
        assertThat(s.blocked()).isEqualTo(1);
        assertThat(s.highRisk()).isEqualTo(1);
        assertThat(s.distinctUsers()).isEqualTo(3);
    }

    @Test
    void aggregate_distinctUsers_deduplicatesSameUser() {
        Instant now = Instant.now();
        store.record(event("t1", "app1", "u1", false, false, now));
        store.record(event("t1", "app1", "u1", true, false, now));
        store.record(event("t1", "app1", "u1", false, true, now));

        UsageStats s = store.aggregate("t1", null, null);
        assertThat(s.total()).isEqualTo(3);
        assertThat(s.distinctUsers()).isEqualTo(1);
    }

    @Test
    void aggregate_blockedAndHighRisk_overlapCounted() {
        Instant now = Instant.now();
        store.record(event("t1", "app1", "u1", true, true, now));
        store.record(event("t1", "app1", "u2", true, false, now));
        store.record(event("t1", "app1", "u3", false, true, now));
        store.record(event("t1", "app1", "u4", false, false, now));

        UsageStats s = store.aggregate("t1", null, null);
        assertThat(s.total()).isEqualTo(4);
        assertThat(s.blocked()).isEqualTo(2);
        assertThat(s.highRisk()).isEqualTo(2);
    }

    @Test
    void aggregate_tenantIsolation_doesNotLeak() {
        Instant now = Instant.now();
        store.record(event("t1", "app1", "u1", false, false, now));
        store.record(event("t2", "app1", "u1", true, true, now));

        UsageStats s1 = store.aggregate("t1", null, null);
        assertThat(s1.total()).isEqualTo(1);
        assertThat(s1.blocked()).isZero();

        UsageStats s2 = store.aggregate("t2", null, null);
        assertThat(s2.total()).isEqualTo(1);
        assertThat(s2.blocked()).isEqualTo(1);
        assertThat(s2.highRisk()).isEqualTo(1);
    }

    @Test
    void aggregate_withFromTo_filtersByTimeRange() {
        Instant base = Instant.parse("2026-01-15T00:00:00Z");
        store.record(event("t1", "app1", "u1", false, false, base.minus(2, ChronoUnit.DAYS))); // before range
        store.record(event("t1", "app1", "u2", false, false, base));                             // at from
        store.record(event("t1", "app1", "u3", true, false, base.plus(1, ChronoUnit.DAYS)));    // in range
        store.record(event("t1", "app1", "u4", false, true, base.plus(3, ChronoUnit.DAYS)));    // after range

        Instant from = base.minus(1, ChronoUnit.DAYS);
        Instant to = base.plus(2, ChronoUnit.DAYS);
        UsageStats s = store.aggregate("t1", from, to);
        assertThat(s.total()).isEqualTo(2);
        assertThat(s.blocked()).isEqualTo(1);
        assertThat(s.highRisk()).isZero();
    }

    @Test
    void aggregate_nullFrom_includesAllUpTo() {
        Instant base = Instant.parse("2026-01-15T00:00:00Z");
        store.record(event("t1", "app1", "u1", false, false, base.minus(5, ChronoUnit.DAYS)));
        store.record(event("t1", "app1", "u2", true, false, base));

        UsageStats s = store.aggregate("t1", null, base);
        assertThat(s.total()).isEqualTo(2);
        assertThat(s.blocked()).isEqualTo(1);
    }

    @Test
    void aggregate_nullTo_includesUpToNow() {
        Instant past = Instant.now().minus(1, ChronoUnit.HOURS);
        Instant future = Instant.now().plus(1, ChronoUnit.DAYS);
        store.record(event("t1", "app1", "u1", false, false, past));
        store.record(event("t1", "app1", "u2", true, false, future));

        UsageStats s = store.aggregate("t1", null, null);
        // to=null => upper=now(), so future event excluded
        assertThat(s.total()).isEqualTo(1);
    }

    @Test
    void aggregate_nullUser_notCountedAsDistinctUser() {
        Instant now = Instant.now();
        store.record(event("t1", "app1", null, false, false, now));
        store.record(event("t1", "app1", "", false, false, now));
        store.record(event("t1", "app1", "  ", false, false, now));
        store.record(event("t1", "app1", "u1", false, false, now));

        UsageStats s = store.aggregate("t1", null, null);
        assertThat(s.total()).isEqualTo(4);
        assertThat(s.distinctUsers()).isEqualTo(1);
    }

    @Test
    void clear_removesAllEvents() {
        store.record(event("t1", "app1", "u1", false, false, Instant.now()));
        store.record(event("t2", "app1", "u2", true, true, Instant.now()));

        store.clear();

        assertThat(store.aggregate("t1", null, null).total()).isZero();
        assertThat(store.aggregate("t2", null, null).total()).isZero();
    }

    @Test
    void clear_onEmptyStore_isNoop() {
        store.clear();
        assertThat(store.aggregate("t1", null, null).total()).isZero();
    }

    @Test
    void record_nullTimestamp_defaultsToNow() {
        UsageEvent e = new UsageEvent("t1", "app1", "u1", false, false, null);
        Instant before = Instant.now();
        store.record(e);

        UsageStats s = store.aggregate("t1", null, null);
        assertThat(s.total()).isEqualTo(1);
        // event timestamp defaulted to now, so it falls within [null, now-ish]
    }
}

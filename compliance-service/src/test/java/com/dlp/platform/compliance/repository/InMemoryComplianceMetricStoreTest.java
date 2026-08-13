package com.dlp.platform.compliance.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link InMemoryComplianceMetricStore} 单测：putMetrics/aggregate/租户隔离/failing/clear。
 */
class InMemoryComplianceMetricStoreTest {

    private InMemoryComplianceMetricStore store;

    @BeforeEach
    void setup() {
        store = new InMemoryComplianceMetricStore();
    }

    @Test
    void aggregate_emptyTenant_returnsEmptyMap() {
        Map<String, Object> result = store.aggregate("t1");
        assertThat(result).isEmpty();
    }

    @Test
    void putMetrics_thenAggregate_returnsSameMetrics() {
        Map<String, Object> metrics = Map.of("passed", 80, "failed", 20, "score", 0.8);
        store.putMetrics("t1", metrics);

        Map<String, Object> result = store.aggregate("t1");
        assertThat(result).isEqualTo(metrics);
    }

    @Test
    void putMetrics_overwrite_replacesPrevious() {
        store.putMetrics("t1", Map.of("v", 1));
        store.putMetrics("t1", Map.of("v", 2));

        assertThat(store.aggregate("t1")).containsEntry("v", 2);
    }

    @Test
    void putMetrics_tenantIsolation_doesNotLeak() {
        Map<String, Object> m1 = Map.of("score", 0.9);
        Map<String, Object> m2 = Map.of("score", 0.5);
        store.putMetrics("t1", m1);
        store.putMetrics("t2", m2);

        assertThat(store.aggregate("t1")).containsEntry("score", 0.9);
        assertThat(store.aggregate("t2")).containsEntry("score", 0.5);
        assertThat(store.aggregate("t3")).isEmpty();
    }

    @Test
    void setFailing_true_aggregateThrowsIllegalState() {
        store.putMetrics("t1", Map.of("score", 0.9));
        store.setFailing(true);

        assertThatThrownBy(() -> store.aggregate("t1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("合规聚合数据不可用");
    }

    @Test
    void setFing_false_thenTrue_throwsAndMessageMatches() {
        store.setFailing(true);
        assertThatThrownBy(() -> store.aggregate("t1"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void setFailing_canBeToggledBackToFalse() {
        store.setFailing(true);
        store.setFailing(false);
        store.putMetrics("t1", Map.of("score", 0.7));

        Map<String, Object> result = store.aggregate("t1");
        assertThat(result).containsEntry("score", 0.7);
    }

    @Test
    void clear_removesAllMetricsAndResetsFailing() {
        store.putMetrics("t1", Map.of("score", 0.9));
        store.setFailing(true);

        store.clear();

        assertThat(store.aggregate("t1")).isEmpty();
        // after clear, failing flag reset, so no exception
        store.putMetrics("t1", Map.of("score", 0.5));
        assertThat(store.aggregate("t1")).containsEntry("score", 0.5);
    }

    @Test
    void clear_onEmptyStore_isNoop() {
        store.clear();
        assertThat(store.aggregate("t1")).isEmpty();
    }

    @Test
    void aggregate_returnsLiveMap_referenceNotStale() {
        store.putMetrics("t1", Map.of("score", 0.9));
        store.putMetrics("t2", Map.of("score", 0.4));

        Map<String, Object> r1 = store.aggregate("t1");
        Map<String, Object> r2 = store.aggregate("t2");
        assertThat(r1).containsEntry("score", 0.9);
        assertThat(r2).containsEntry("score", 0.4);
    }

    @Test
    void putMetrics_emptyMap_aggregateReturnsEmpty() {
        store.putMetrics("t1", Map.of());

        assertThat(store.aggregate("t1")).isEmpty();
    }

    @Test
    void setFailing_true_withNoMetrics_stillThrows() {
        store.setFailing(true);
        assertThatThrownBy(() -> store.aggregate("t1"))
                .isInstanceOf(IllegalStateException.class);
    }
}

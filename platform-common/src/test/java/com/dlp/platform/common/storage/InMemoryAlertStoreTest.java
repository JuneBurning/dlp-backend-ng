package com.dlp.platform.common.storage;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.model.Alert;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link InMemoryAlertStore} 单元测试：持久化/检索过滤/分页/按 id 查找/状态更新/租户隔离/计数/清空。
 */
class InMemoryAlertStoreTest {

    private static Alert alert(String id, String tenant, String ruleId, AlertSeverity severity,
                               AlertStatus status, String domain) {
        return new Alert(id, tenant, ruleId, severity, 0.5, List.of(), status, domain);
    }

    @Test
    void persistStoresAndAssignsId() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        Alert a = alert("a-1", "t1", "rule-1", AlertSeverity.HIGH, AlertStatus.NEW, "endpoint");
        store.persist(a);

        assertThat(store.findById("t1", "a-1")).contains(a);
        assertThat(store.count("t1")).isEqualTo(1);
    }

    @Test
    void alertWithBlankTenantIdCannotBeConstructed() {
        // Alert 紧凑构造器强制校验 tenantId（持久化前置护栏，使 persist 的再校验为冗余防御）
        assertThatThrownBy(() -> new Alert("a-1", " ", "rule-1", AlertSeverity.LOW,
                0.5, List.of(), AlertStatus.NEW, "endpoint"))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
        assertThatThrownBy(() -> new Alert("a-1", null, "rule-1", AlertSeverity.LOW,
                0.5, List.of(), AlertStatus.NEW, "endpoint"))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
    }

    @Test
    void searchFiltersByDomain() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        store.persist(alert("a-1", "t1", "r", AlertSeverity.LOW, AlertStatus.NEW, "endpoint"));
        store.persist(alert("a-2", "t1", "r", AlertSeverity.LOW, AlertStatus.NEW, "network"));
        store.persist(alert("a-3", "t1", "r", AlertSeverity.LOW, AlertStatus.NEW, "endpoint"));

        Page<Alert> res = store.search("t1",
                new AlertQuery("endpoint", null, null, null, null, null, null),
                PageRequest.defaults());
        assertThat(res.getData()).extracting(Alert::alertId).containsExactly("a-1", "a-3");
        assertThat(res.getTotalCount()).isEqualTo(2);
    }

    @Test
    void searchFiltersBySeverityAndStatus() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        store.persist(alert("a-1", "t1", "r", AlertSeverity.HIGH, AlertStatus.NEW, "x"));
        store.persist(alert("a-2", "t1", "r", AlertSeverity.LOW, AlertStatus.CLOSED, "x"));
        store.persist(alert("a-3", "t1", "r", AlertSeverity.HIGH, AlertStatus.INVESTIGATING, "x"));

        Page<Alert> res = store.search("t1",
                new AlertQuery(null, AlertSeverity.HIGH, AlertStatus.INVESTIGATING, null, null, null, null),
                PageRequest.defaults());
        assertThat(res.getData()).extracting(Alert::alertId).containsExactly("a-3");
    }

    @Test
    void searchFiltersByRuleId() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        store.persist(alert("a-1", "t1", "rule-a", AlertSeverity.LOW, AlertStatus.NEW, "x"));
        store.persist(alert("a-2", "t1", "rule-b", AlertSeverity.LOW, AlertStatus.NEW, "x"));
        store.persist(alert("a-3", "t1", "rule-a", AlertSeverity.LOW, AlertStatus.NEW, "x"));

        Page<Alert> res = store.search("t1",
                new AlertQuery(null, null, null, "rule-a", null, null, null),
                PageRequest.defaults());
        assertThat(res.getData()).extracting(Alert::alertId).containsExactly("a-1", "a-3");
    }

    @Test
    void searchPaginatesResults() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        for (int i = 1; i <= 5; i++) {
            store.persist(alert("a-" + i, "t1", "r", AlertSeverity.LOW, AlertStatus.NEW, "x"));
        }
        // 5 条按 alertId 升序：a-1..a-5。page=2 size=2 → 第 3、4 条。
        Page<Alert> res = store.search("t1",
                new AlertQuery(null, null, null, null, null, null, null),
                PageRequest.of(2, 2));
        assertThat(res.getData()).extracting(Alert::alertId).containsExactly("a-3", "a-4");
        assertThat(res.getTotalCount()).isEqualTo(5);
    }

    @Test
    void findByIdMissingReturnsEmpty() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        assertThat(store.findById("t1", "missing")).isEmpty();
    }

    @Test
    void findByIdsReturnsMatchingPreservingAbsent() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        store.persist(alert("a-1", "t1", "r", AlertSeverity.LOW, AlertStatus.NEW, "x"));
        store.persist(alert("a-2", "t1", "r", AlertSeverity.LOW, AlertStatus.NEW, "x"));

        List<Alert> got = store.findByIds("t1", List.of("a-2", "absent", "a-1"));
        assertThat(got).extracting(Alert::alertId).containsExactly("a-2", "a-1");
    }

    @Test
    void findByIdsIsTenantIsolated() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        store.persist(alert("a-1", "t1", "r", AlertSeverity.LOW, AlertStatus.NEW, "x"));
        store.persist(alert("a-1", "t2", "r", AlertSeverity.LOW, AlertStatus.NEW, "x"));

        assertThat(store.findByIds("t1", List.of("a-1"))).hasSize(1);
        assertThat(store.findByIds("t2", List.of("a-1"))).hasSize(1);
        assertThat(store.findById("t1", "a-1")).isPresent();
    }

    @Test
    void updateStatusReplacesInstance() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        store.persist(alert("a-1", "t1", "r", AlertSeverity.LOW, AlertStatus.NEW, "x"));

        boolean ok = store.updateStatus("t1", "a-1", AlertStatus.CLOSED);
        assertThat(ok).isTrue();
        Alert updated = store.findById("t1", "a-1").orElseThrow();
        assertThat(updated.status()).isEqualTo(AlertStatus.CLOSED);
        assertThat(updated.severity()).isEqualTo(AlertSeverity.LOW);
        assertThat(updated.ruleId()).isEqualTo("r");
    }

    @Test
    void updateStatusMissingReturnsFalse() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        assertThat(store.updateStatus("t1", "absent", AlertStatus.CLOSED)).isFalse();
    }

    @Test
    void searchIsTenantIsolated() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        store.persist(alert("a-1", "t1", "r", AlertSeverity.LOW, AlertStatus.NEW, "x"));
        store.persist(alert("a-2", "t2", "r", AlertSeverity.LOW, AlertStatus.NEW, "x"));

        Page<Alert> t1 = store.search("t1",
                new AlertQuery(null, null, null, null, null, null, null), PageRequest.defaults());
        Page<Alert> t2 = store.search("t2",
                new AlertQuery(null, null, null, null, null, null, null), PageRequest.defaults());
        assertThat(t1.getData()).extracting(Alert::alertId).containsExactly("a-1");
        assertThat(t2.getData()).extracting(Alert::alertId).containsExactly("a-2");
        assertThat(store.count("t1")).isEqualTo(1);
        assertThat(store.count("t2")).isEqualTo(1);
    }

    @Test
    void clearRemovesAll() {
        InMemoryAlertStore store = new InMemoryAlertStore();
        store.persist(alert("a-1", "t1", "r", AlertSeverity.LOW, AlertStatus.NEW, "x"));
        store.clear();
        assertThat(store.count("t1")).isZero();
        assertThat(store.findById("t1", "a-1")).isEmpty();
        assertThat(store.search("t1",
                new AlertQuery(null, null, null, null, null, null, null), PageRequest.defaults())
                .getTotalCount()).isZero();
    }
}

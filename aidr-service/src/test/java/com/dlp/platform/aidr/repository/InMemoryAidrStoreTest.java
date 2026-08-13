package com.dlp.platform.aidr.repository;

import com.dlp.platform.aidr.domain.AccessLog;
import com.dlp.platform.aidr.domain.AiApp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InMemoryAidrStore} 单测：putApp/findApps/putLog/findLogs/租户隔离/clear。
 */
class InMemoryAidrStoreTest {

    private InMemoryAidrStore store;

    @BeforeEach
    void setup() {
        store = new InMemoryAidrStore();
    }

    private AiApp app(String id, String tenant) {
        return new AiApp(id, tenant, "app-" + id, "chatbot");
    }

    private AccessLog log(String id, String tenant) {
        return new AccessLog(id, tenant, "app-1", Instant.parse("2026-01-01T00:00:00Z"), Map.of("action", "query"));
    }

    @Test
    void findApps_empty_returnsEmptyList() {
        assertThat(store.findApps("t1")).isEmpty();
    }

    @Test
    void findLogs_empty_returnsEmptyList() {
        assertThat(store.findLogs("t1")).isEmpty();
    }

    @Test
    void putApp_thenFindApps_returnsApp() {
        AiApp a = app("a1", "t1");
        store.putApp(a);

        List<AiApp> result = store.findApps("t1");
        assertThat(result).hasSize(1);
        assertThat(result.get(0)).isEqualTo(a);
    }

    @Test
    void putLog_thenFindLogs_returnsLog() {
        AccessLog l = log("l1", "t1");
        store.putLog(l);

        List<AccessLog> result = store.findLogs("t1");
        assertThat(result).hasSize(1);
        assertThat(result.get(0)).isEqualTo(l);
    }

    @Test
    void putApp_multiple_preservesInsertionOrder() {
        AiApp a1 = app("a1", "t1");
        AiApp a2 = app("a2", "t1");
        AiApp a3 = app("a3", "t1");
        store.putApp(a1);
        store.putApp(a2);
        store.putApp(a3);

        assertThat(store.findApps("t1")).containsExactly(a1, a2, a3);
    }

    @Test
    void putLog_multiple_preservesInsertionOrder() {
        AccessLog l1 = new AccessLog("l1", "t1", "app-1", Instant.parse("2026-01-03T00:00:00Z"), Map.of());
        AccessLog l2 = new AccessLog("l2", "t1", "app-1", Instant.parse("2026-01-01T00:00:00Z"), Map.of());
        AccessLog l3 = new AccessLog("l3", "t1", "app-1", Instant.parse("2026-01-02T00:00:00Z"), Map.of());
        store.putLog(l1);
        store.putLog(l2);
        store.putLog(l3);

        assertThat(store.findLogs("t1")).containsExactly(l1, l2, l3);
    }

    @Test
    void putApp_tenantIsolation_doesNotLeak() {
        store.putApp(app("a1", "t1"));
        store.putApp(app("a2", "t2"));

        assertThat(store.findApps("t1")).hasSize(1);
        assertThat(store.findApps("t1").get(0).appId()).isEqualTo("a1");
        assertThat(store.findApps("t2")).hasSize(1);
        assertThat(store.findApps("t2").get(0).appId()).isEqualTo("a2");
        assertThat(store.findApps("t3")).isEmpty();
    }

    @Test
    void putLog_tenantIsolation_doesNotLeak() {
        store.putLog(log("l1", "t1"));
        store.putLog(log("l2", "t2"));

        assertThat(store.findLogs("t1")).hasSize(1);
        assertThat(store.findLogs("t2")).hasSize(1);
        assertThat(store.findLogs("t3")).isEmpty();
    }

    @Test
    void findApps_returnsImmutableCopy() {
        store.putApp(app("a1", "t1"));
        List<AiApp> result = store.findApps("t1");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> result.add(app("a2", "t1")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void findLogs_returnsImmutableCopy() {
        store.putLog(log("l1", "t1"));
        List<AccessLog> result = store.findLogs("t1");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> result.add(log("l2", "t1")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void clear_removesAllAppsAndLogs() {
        store.putApp(app("a1", "t1"));
        store.putLog(log("l1", "t1"));
        store.putApp(app("a2", "t2"));

        store.clear();

        assertThat(store.findApps("t1")).isEmpty();
        assertThat(store.findApps("t2")).isEmpty();
        assertThat(store.findLogs("t1")).isEmpty();
    }

    @Test
    void clear_onEmptyStore_isNoop() {
        store.clear();
        assertThat(store.findApps("t1")).isEmpty();
        assertThat(store.findLogs("t1")).isEmpty();
    }

    @Test
    void putLog_nullFields_defaultsToEmptyMap() {
        AccessLog l = new AccessLog("l1", "t1", "app-1", Instant.parse("2026-01-01T00:00:00Z"), null);
        store.putLog(l);

        AccessLog retrieved = store.findLogs("t1").get(0);
        assertThat(retrieved.fields()).isEmpty();
    }

    @Test
    void putLog_nullTimestamp_defaultsToNow() {
        Instant before = Instant.now();
        AccessLog l = new AccessLog("l1", "t1", "app-1", null, Map.of());
        store.putLog(l);

        AccessLog retrieved = store.findLogs("t1").get(0);
        assertThat(retrieved.timestamp()).isAfterOrEqualTo(before);
    }

    @Test
    void putApp_mixedTenants_correctCounts() {
        store.putApp(app("a1", "t1"));
        store.putApp(app("a2", "t1"));
        store.putApp(app("a3", "t2"));
        store.putApp(app("a4", "t2"));
        store.putApp(app("a5", "t2"));

        assertThat(store.findApps("t1")).hasSize(2);
        assertThat(store.findApps("t2")).hasSize(3);
    }
}

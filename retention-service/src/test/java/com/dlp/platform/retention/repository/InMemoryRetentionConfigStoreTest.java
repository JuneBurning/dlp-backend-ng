package com.dlp.platform.retention.repository;

import com.dlp.platform.retention.repository.RetentionConfigStore.RetentionConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InMemoryRetentionConfigStore} 单测：register/all/租户隔离/clear。
 */
class InMemoryRetentionConfigStoreTest {

    private InMemoryRetentionConfigStore store;

    @BeforeEach
    void setup() {
        store = new InMemoryRetentionConfigStore();
    }

    private RetentionConfig config(String tenant, int retention, int hot, int warm) {
        return new RetentionConfig(tenant, retention, hot, warm);
    }

    @Test
    void all_empty_returnsEmptyList() {
        assertThat(store.all()).isEmpty();
    }

    @Test
    void register_thenAll_returnsConfig() {
        RetentionConfig c = config("t1", 90, 7, 30);
        store.register(c);

        List<RetentionConfig> result = store.all();
        assertThat(result).hasSize(1);
        assertThat(result.get(0)).isEqualTo(c);
    }

    @Test
    void register_isIdempotentByTenant_overwritesPrevious() {
        RetentionConfig c1 = config("t1", 90, 7, 30);
        RetentionConfig c2 = config("t1", 365, 14, 60);
        store.register(c1);
        store.register(c2);

        List<RetentionConfig> result = store.all();
        assertThat(result).hasSize(1);
        assertThat(result.get(0)).isEqualTo(c2);
        assertThat(result.get(0).retentionDays()).isEqualTo(365);
    }

    @Test
    void register_multipleTenants_allReturned() {
        store.register(config("t1", 90, 7, 30));
        store.register(config("t2", 180, 14, 60));
        store.register(config("t3", 365, 30, 90));

        List<RetentionConfig> result = store.all();
        assertThat(result).hasSize(3);
        assertThat(result).extracting(RetentionConfig::tenantId)
                .containsExactlyInAnyOrder("t1", "t2", "t3");
    }

    @Test
    void all_returnsImmutableCopy() {
        store.register(config("t1", 90, 7, 30));
        List<RetentionConfig> result = store.all();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> result.add(config("t2", 180, 14, 60)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void clear_removesAllConfigs() {
        store.register(config("t1", 90, 7, 30));
        store.register(config("t2", 180, 14, 60));

        store.clear();

        assertThat(store.all()).isEmpty();
    }

    @Test
    void clear_onEmptyStore_isNoop() {
        store.clear();
        assertThat(store.all()).isEmpty();
    }

    @Test
    void register_afterClear_worksCorrectly() {
        store.register(config("t1", 90, 7, 30));
        store.clear();
        store.register(config("t2", 180, 14, 60));

        List<RetentionConfig> result = store.all();
        assertThat(result).hasSize(1);
        assertThat(result.get(0).tenantId()).isEqualTo("t2");
    }

    @Test
    void register_reRegisterSameTenant_updatesIndividualFields() {
        store.register(new RetentionConfig("t1", 90, 7, 30));
        store.register(new RetentionConfig("t1", 90, 14, 60)); // only hot/warm changed

        RetentionConfig retrieved = store.all().get(0);
        assertThat(retrieved.retentionDays()).isEqualTo(90);
        assertThat(retrieved.hotDays()).isEqualTo(14);
        assertThat(retrieved.warmDays()).isEqualTo(60);
    }

    @Test
    void register_nullDays_preservedAsNull() {
        RetentionConfig c = new RetentionConfig("t1", null, null, null);
        store.register(c);

        RetentionConfig retrieved = store.all().get(0);
        assertThat(retrieved.retentionDays()).isNull();
        assertThat(retrieved.hotDays()).isNull();
        assertThat(retrieved.warmDays()).isNull();
    }
}

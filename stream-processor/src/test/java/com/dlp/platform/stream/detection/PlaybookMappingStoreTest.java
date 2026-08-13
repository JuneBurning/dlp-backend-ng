package com.dlp.platform.stream.detection;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link PlaybookMappingStore} 单元测试。
 *
 * <p>Store 以 ruleId 为键全局映射（无租户维度），覆盖 register/lookup/overwrite/clear。
 * 实际类无租户隔离维度，故不臆造租户用例。
 */
class PlaybookMappingStoreTest {

    private PlaybookMappingStore store;

    @BeforeEach
    void setup() {
        store = new PlaybookMappingStore();
    }

    @Test
    void lookup_unknownRule_returnsEmpty() {
        assertThat(store.lookup("rule-nope")).isEmpty();
    }

    @Test
    void register_thenLookup_returnsPlaybook() {
        store.register("r1", "pb-42");
        assertThat(store.lookup("r1")).contains("pb-42");
    }

    @Test
    void register_overwritesExistingMapping() {
        store.register("r1", "pb-a");
        store.register("r1", "pb-b");
        assertThat(store.lookup("r1")).contains("pb-b");
    }

    @Test
    void distinctRuleIdsAreIndependent() {
        store.register("r1", "pb-1");
        store.register("r2", "pb-2");
        assertThat(store.lookup("r1")).contains("pb-1");
        assertThat(store.lookup("r2")).contains("pb-2");
    }

    @Test
    void clear_dropsAllMappings() {
        store.register("r1", "pb-1");
        store.register("r2", "pb-2");
        store.clear();
        assertThat(store.lookup("r1")).isEmpty();
        assertThat(store.lookup("r2")).isEmpty();
    }
}

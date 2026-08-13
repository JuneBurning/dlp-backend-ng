package com.dlp.platform.common.storage;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link InMemoryObjectStore} 单元测试：put（返回 ref=tenantId/key）/exists/get/delete/count/null 内容/清空。
 */
class InMemoryObjectStoreTest {

    @Test
    void putReturnsTenantSlashKeyRef() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        byte[] content = "hello".getBytes(StandardCharsets.UTF_8);
        String ref = store.put("t1", "obj-1", content);
        assertThat(ref).isEqualTo("t1/obj-1");
        assertThat(store.count()).isEqualTo(1);
    }

    @Test
    void putBlankTenantIdThrows() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        assertThatThrownBy(() -> store.put(" ", "k", new byte[0]))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
    }

    @Test
    void putNullContentStoredAsEmpty() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        String ref = store.put("t1", "obj-1", null);
        byte[] got = store.get(ref);
        assertThat(got).isEmpty();
        assertThat(store.count()).isEqualTo(1);
    }

    @Test
    void existsChecksByObjectRef() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        String ref = store.put("t1", "obj-1", new byte[]{1, 2, 3});
        assertThat(store.exists(ref)).isTrue();
        assertThat(store.exists("t1/absent")).isFalse();
        assertThat(store.exists(null)).isFalse();
    }

    @Test
    void getReturnsContent() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        byte[] content = "data".getBytes(StandardCharsets.UTF_8);
        String ref = store.put("t1", "obj-1", content);
        assertThat(store.get(ref)).isEqualTo(content);
    }

    @Test
    void getMissingReturnsNull() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        assertThat(store.get("t1/absent")).isNull();
    }

    @Test
    void deleteRemovesAndReturnsTrue() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        String ref = store.put("t1", "obj-1", new byte[]{1});
        assertThat(store.delete(ref)).isTrue();
        assertThat(store.exists(ref)).isFalse();
        assertThat(store.count()).isZero();
    }

    @Test
    void deleteMissingReturnsFalse() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        assertThat(store.delete("t1/absent")).isFalse();
    }

    @Test
    void putOverwritesSameRef() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        byte[] first = "first".getBytes(StandardCharsets.UTF_8);
        byte[] second = "second".getBytes(StandardCharsets.UTF_8);
        String ref1 = store.put("t1", "obj-1", first);
        String ref2 = store.put("t1", "obj-1", second);

        assertThat(ref1).isEqualTo(ref2);
        assertThat(store.count()).isEqualTo(1);
        assertThat(store.get(ref1)).isEqualTo(second);
    }

    @Test
    void putTenantIsolation() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        store.put("t1", "shared-key", new byte[]{1});
        store.put("t2", "shared-key", new byte[]{2});
        assertThat(store.count()).isEqualTo(2);
        assertThat(store.exists("t1/shared-key")).isTrue();
        assertThat(store.exists("t2/shared-key")).isTrue();
        assertThat(store.get("t1/shared-key")).containsExactly(1);
        assertThat(store.get("t2/shared-key")).containsExactly(2);
    }

    @Test
    void clearRemovesAllObjects() {
        InMemoryObjectStore store = new InMemoryObjectStore();
        store.put("t1", "a", new byte[]{1});
        store.put("t2", "b", new byte[]{2});
        store.clear();
        assertThat(store.count()).isZero();
        assertThat(store.exists("t1/a")).isFalse();
    }
}

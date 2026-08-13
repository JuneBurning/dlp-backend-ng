package com.dlp.platform.common.storage;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InMemoryDlqStore} 单元测试：入队/到期/更新/移除/耗尽/计数/清空。
 */
class InMemoryDlqStoreTest {

    private static DlqEntry entry(String id, Instant nextAttemptAt) {
        return new DlqEntry(id, "topic", "t1", "payload", 1, nextAttemptAt, Instant.now(), "err");
    }

    @Test
    void enqueueAndCount() {
        InMemoryDlqStore store = new InMemoryDlqStore();
        store.enqueue(entry("d-1", Instant.now().minusSeconds(10)));
        store.enqueue(entry("d-2", Instant.now().minusSeconds(10)));
        assertThat(store.count()).isEqualTo(2);
        assertThat(store.all()).hasSize(2);
    }

    @Test
    void dueNowReturnsDueAndNotExhausted() {
        InMemoryDlqStore store = new InMemoryDlqStore();
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        store.enqueue(entry("due-now", now.minusSeconds(5)));   // nextAttemptAt <= now
        store.enqueue(entry("future", now.plusSeconds(60)));    // nextAttemptAt > now
        store.enqueue(entry("null-when", null));                 // null → 立即到期

        var due = store.dueNow(now);
        assertThat(due).extracting(DlqEntry::id).containsExactlyInAnyOrder("due-now", "null-when");
    }

    @Test
    void updateReplacesEntry() {
        InMemoryDlqStore store = new InMemoryDlqStore();
        store.enqueue(entry("d-1", Instant.now().minusSeconds(10)));
        DlqEntry updated = new DlqEntry("d-1", "topic", "t1", "payload", 2,
                Instant.now().plusSeconds(30), Instant.now(), "retry");
        store.update(updated);

        assertThat(store.all()).hasSize(1);
        assertThat(store.all().get(0).attempts()).isEqualTo(2);
        assertThat(store.all().get(0).lastError()).isEqualTo("retry");
    }

    @Test
    void removeDeletesEntry() {
        InMemoryDlqStore store = new InMemoryDlqStore();
        store.enqueue(entry("d-1", null));
        store.enqueue(entry("d-2", null));
        store.remove("d-1");
        assertThat(store.count()).isEqualTo(1);
        assertThat(store.all()).extracting(DlqEntry::id).containsExactly("d-2");
    }

    @Test
    void markExhaustedMovesToExhaustedSet() {
        InMemoryDlqStore store = new InMemoryDlqStore();
        store.enqueue(entry("d-1", null));
        store.markExhausted(entry("d-1", null));

        // 主体集合中已无此条目
        assertThat(store.count()).isZero();
        assertThat(store.all()).isEmpty();
        // 进入 exhausted 集合（不丢弃）
        assertThat(store.exhaustedCount()).isEqualTo(1);
        assertThat(store.exhausted()).extracting(DlqEntry::id).containsExactly("d-1");
    }

    @Test
    void exhaustedCountIndependentOfActiveCount() {
        InMemoryDlqStore store = new InMemoryDlqStore();
        store.enqueue(entry("d-1", null));
        store.enqueue(entry("d-2", null));
        store.markExhausted(entry("d-2", null));
        store.markExhausted(entry("d-3", null));

        assertThat(store.count()).isEqualTo(1);
        assertThat(store.exhaustedCount()).isEqualTo(2);
    }

    @Test
    void clearRemovesActiveAndExhausted() {
        InMemoryDlqStore store = new InMemoryDlqStore();
        store.enqueue(entry("d-1", null));
        store.markExhausted(entry("d-2", null));
        store.clear();
        assertThat(store.count()).isZero();
        assertThat(store.exhaustedCount()).isZero();
        assertThat(store.all()).isEmpty();
        assertThat(store.exhausted()).isEmpty();
    }
}

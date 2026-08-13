package com.dlp.platform.common.storage;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * {@link InMemoryVectorStore} 单元测试：upsert 覆盖同 id/search 余弦排序 + topK/租户隔离/清空。
 */
class InMemoryVectorStoreTest {

    private static float[] f(float... v) {
        return v;
    }

    @Test
    void upsertAddsEntry() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert("t1", "v-1", f(0.1f, 0.9f), Map.of("k", "v"));
        var hits = store.search("t1", f(0.1f, 0.9f), 10);
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).id()).isEqualTo("v-1");
        assertThat(hits.get(0).similarity()).isCloseTo(1.0, within(1e-6));
        assertThat(hits.get(0).metadata()).containsEntry("k", "v");
    }

    @Test
    void upsertOverwritesSameId() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert("t1", "v-1", f(1f, 0f), Map.of("v", 1));
        store.upsert("t1", "v-1", f(0f, 1f), Map.of("v", 2));

        var hits = store.search("t1", f(1f, 0f), 10);
        assertThat(hits).hasSize(1);  // 覆盖后仍只有一条
        assertThat(hits.get(0).id()).isEqualTo("v-1");
        assertThat(hits.get(0).metadata()).containsEntry("v", 2);
        // 第二次向量 [0,1] 与查询 [1,0] 正交，余弦相似度 0
        assertThat(hits.get(0).similarity()).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void upsertNullMetadataDefaultsToEmpty() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert("t1", "v-1", f(0.5f, 0.5f), null);
        var hits = store.search("t1", f(0.5f, 0.5f), 10);
        assertThat(hits.get(0).metadata()).isEmpty();
    }

    @Test
    void searchRanksByCosineSimilarityDesc() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert("t1", "orthogonal", f(0f, 1f), Map.of());
        store.upsert("t1", "parallel", f(1f, 0f), Map.of());
        store.upsert("t1", "half", f(1f, 1f), Map.of());

        float[] query = f(1f, 0f);
        var hits = store.search("t1", query, 10);
        // parallel: 1.0, half: ~0.707, orthogonal: 0.0
        assertThat(hits.get(0).id()).isEqualTo("parallel");
        assertThat(hits.get(0).similarity()).isCloseTo(1.0, within(1e-6));
        assertThat(hits.get(1).id()).isEqualTo("half");
        assertThat(hits.get(1).similarity()).isCloseTo(0.7071, within(1e-3));
        assertThat(hits.get(2).id()).isEqualTo("orthogonal");
        assertThat(hits.get(2).similarity()).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void searchRespectsTopK() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        for (int i = 0; i < 5; i++) {
            store.upsert("t1", "v-" + i, f((float) i, 0f), Map.of());
        }
        var hits = store.search("t1", f(1f, 0f), 2);
        assertThat(hits).hasSize(2);
    }

    @Test
    void searchIsTenantIsolated() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert("t1", "v-1", f(1f, 0f), Map.of());
        store.upsert("t2", "v-1", f(0f, 1f), Map.of());

        var t1Hits = store.search("t1", f(1f, 0f), 10);
        var t2Hits = store.search("t2", f(1f, 0f), 10);
        assertThat(t1Hits).hasSize(1);
        assertThat(t2Hits).hasSize(1);
        assertThat(t1Hits.get(0).similarity()).isCloseTo(1.0, within(1e-6));
        assertThat(t2Hits.get(0).similarity()).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void searchEmptyTenantReturnsEmpty() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        var hits = store.search("absent", f(1f, 0f), 10);
        assertThat(hits).isEmpty();
    }

    @Test
    void cosineWithMismatchedLengthReturnsZero() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert("t1", "v-1", f(1f, 1f, 1f), Map.of());
        var hits = store.search("t1", f(1f, 1f), 10);
        assertThat(hits.get(0).similarity()).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void cosineWithZeroVectorReturnsZero() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert("t1", "v-1", f(0f, 0f), Map.of());
        var hits = store.search("t1", f(1f, 0f), 10);
        assertThat(hits.get(0).similarity()).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void clearRemovesAllVectors() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert("t1", "v-1", f(1f, 0f), Map.of());
        store.upsert("t2", "v-2", f(0f, 1f), Map.of());
        store.clear();
        assertThat(store.search("t1", f(1f, 0f), 10)).isEmpty();
        assertThat(store.search("t2", f(0f, 1f), 10)).isEmpty();
    }
}

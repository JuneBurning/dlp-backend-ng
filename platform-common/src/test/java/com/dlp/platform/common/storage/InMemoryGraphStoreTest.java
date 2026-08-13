package com.dlp.platform.common.storage;

import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.model.Relationship;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link InMemoryGraphStore} 单元测试：添加关系/BFS 血缘（仅 derive 边，maxDepth 截断）/
 * 邻居查询/租户隔离/计数/清空。
 */
class InMemoryGraphStoreTest {

    private static Relationship derive(String from, String to, String tenant) {
        return new Relationship(from, to, tenant, RelType.DERIVE, 1.0, Instant.parse("2026-01-01T00:00:00Z"));
    }

    private static Relationship access(String from, String to, String tenant) {
        return new Relationship(from, to, tenant, RelType.ACCESS, 1.0, Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void addRelationshipIncrementsCount() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        store.addRelationship(derive("a", "b", "t1"));
        store.addRelationship(access("a", "c", "t1"));
        assertThat(store.count()).isEqualTo(2);
    }

    @Test
    void addRelationshipBlankTenantThrows() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        assertThatThrownBy(() -> store.addRelationship(derive("a", "b", " ")))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
    }

    @Test
    void lineageBfsWalksDeriveEdges() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        // a -> b -> c (derive 链)
        store.addRelationship(derive("a", "b", "t1"));
        store.addRelationship(derive("b", "c", "t1"));
        // access 边不应被血缘遍历
        store.addRelationship(access("a", "x", "t1"));

        LineageGraph g = store.lineage("t1", "a", 10);
        assertThat(g.rootAssetId()).isEqualTo("a");
        assertThat(g.nodes()).containsExactlyInAnyOrder("a", "b", "c");
        assertThat(g.edges()).hasSize(2);
        assertThat(g.truncated()).isFalse();
    }

    @Test
    void lineageMaxDepthTruncates() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        // a -> b -> c -> d
        store.addRelationship(derive("a", "b", "t1"));
        store.addRelationship(derive("b", "c", "t1"));
        store.addRelationship(derive("c", "d", "t1"));

        // maxDepth=1：仅展开一层 a->b；frontier 仍有 b 未展开 → truncated
        LineageGraph g = store.lineage("t1", "a", 1);
        assertThat(g.nodes()).containsExactlyInAnyOrder("a", "b");
        assertThat(g.edges()).hasSize(1);
        assertThat(g.truncated()).isTrue();
        assertThat(g.depth()).isEqualTo(1);
    }

    @Test
    void lineageMaxDepthTwoReachesFullChain() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        store.addRelationship(derive("a", "b", "t1"));
        store.addRelationship(derive("b", "c", "t1"));
        store.addRelationship(derive("c", "d", "t1"));

        // maxDepth=2：a->b->c，但 c->d 未展开 → truncated
        LineageGraph g = store.lineage("t1", "a", 2);
        assertThat(g.nodes()).containsExactlyInAnyOrder("a", "b", "c");
        assertThat(g.truncated()).isTrue();
        assertThat(g.depth()).isEqualTo(2);
    }

    @Test
    void lineageStopsWhenNoFurtherDeriveEdges() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        store.addRelationship(derive("a", "b", "t1"));

        // 无后续边 → frontier 空 → 不截断
        LineageGraph g = store.lineage("t1", "a", 10);
        assertThat(g.nodes()).containsExactlyInAnyOrder("a", "b");
        assertThat(g.truncated()).isFalse();
    }

    @Test
    void lineageAvoidsCycles() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        // 环 a -> b -> a
        store.addRelationship(derive("a", "b", "t1"));
        store.addRelationship(derive("b", "a", "t1"));

        LineageGraph g = store.lineage("t1", "a", 10);
        assertThat(g.nodes()).containsExactlyInAnyOrder("a", "b");
        assertThat(g.truncated()).isFalse();
    }

    @Test
    void lineageIsTenantIsolated() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        store.addRelationship(derive("a", "b", "t1"));
        store.addRelationship(derive("b", "c", "t1"));
        store.addRelationship(derive("a", "z", "t2"));

        LineageGraph t1 = store.lineage("t1", "a", 10);
        LineageGraph t2 = store.lineage("t2", "a", 10);
        assertThat(t1.nodes()).containsExactlyInAnyOrder("a", "b", "c");
        assertThat(t2.nodes()).containsExactlyInAnyOrder("a", "z");
    }

    @Test
    void lineageForUnknownRootReturnsJustRoot() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        store.addRelationship(derive("a", "b", "t1"));

        LineageGraph g = store.lineage("t1", "unknown", 10);
        assertThat(g.nodes()).containsExactly("unknown");
        assertThat(g.edges()).isEmpty();
        assertThat(g.truncated()).isFalse();
    }

    @Test
    void neighborsReturnsBothDirections() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        store.addRelationship(derive("a", "b", "t1"));
        store.addRelationship(access("b", "c", "t1"));
        store.addRelationship(derive("c", "d", "t1"));

        // b 既是 a->b 的 to，又是 b->c 的 from
        var neighbors = store.neighbors("t1", "b");
        assertThat(neighbors).hasSize(2);
        assertThat(neighbors).extracting(Relationship::from).contains("a", "b");
    }

    @Test
    void neighborsIsTenantIsolated() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        store.addRelationship(derive("a", "b", "t1"));
        store.addRelationship(derive("a", "b", "t2"));

        assertThat(store.neighbors("t1", "a")).hasSize(1);
        assertThat(store.neighbors("t2", "a")).hasSize(1);
        assertThat(store.neighbors("t1", "b")).hasSize(1);
        assertThat(store.neighbors("t3", "a")).isEmpty();
    }

    @Test
    void clearRemovesAllRelationships() {
        InMemoryGraphStore store = new InMemoryGraphStore();
        store.addRelationship(derive("a", "b", "t1"));
        store.addRelationship(derive("a", "c", "t2"));
        store.clear();
        assertThat(store.count()).isZero();
        assertThat(store.neighbors("t1", "a")).isEmpty();
        assertThat(store.lineage("t1", "a", 10).nodes()).containsExactly("a");
    }
}

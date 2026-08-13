package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Segment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link InMemorySegmentStore} 单测：put/find/租户隔离/clear。
 */
class InMemorySegmentStoreTest {

    private InMemorySegmentStore store;

    @BeforeEach
    void setup() {
        store = new InMemorySegmentStore();
    }

    @Test
    void findByTenant_empty_returnsEmptyList() {
        assertThat(store.findByTenant("t1")).isEmpty();
    }

    @Test
    void put_thenFindByTenant_returnsSegment() {
        Segment s = new Segment("s1", "t1", "office", "10.0.0.0/24");
        store.put(s);

        List<Segment> result = store.findByTenant("t1");
        assertThat(result).hasSize(1);
        assertThat(result.get(0)).isEqualTo(s);
    }

    @Test
    void put_multipleAppends_preservesOrder() {
        Segment s1 = new Segment("s1", "t1", "office", "10.0.0.0/24");
        Segment s2 = new Segment("s2", "t1", "dc", "172.16.0.0/16");
        store.put(s1);
        store.put(s2);

        List<Segment> result = store.findByTenant("t1");
        assertThat(result).containsExactly(s1, s2);
    }

    @Test
    void findByTenant_returnsImmutableCopy() {
        store.put(new Segment("s1", "t1", "office", "10.0.0.0/24"));

        List<Segment> result = store.findByTenant("t1");
        assertThatThrownBy(() -> result.add(new Segment("s2", "t1", "dc", "172.16.0.0/16")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void put_tenantIsolation_doesNotLeakAcrossTenants() {
        Segment s1 = new Segment("s1", "t1", "office", "10.0.0.0/24");
        Segment s2 = new Segment("s2", "t2", "dc", "172.16.0.0/16");
        store.put(s1);
        store.put(s2);

        assertThat(store.findByTenant("t1")).containsExactly(s1);
        assertThat(store.findByTenant("t2")).containsExactly(s2);
        assertThat(store.findByTenant("t3")).isEmpty();
    }

    @Test
    void clear_removesAllSegments() {
        store.put(new Segment("s1", "t1", "office", "10.0.0.0/24"));
        store.put(new Segment("s2", "t2", "dc", "172.16.0.0/16"));

        store.clear();

        assertThat(store.findByTenant("t1")).isEmpty();
        assertThat(store.findByTenant("t2")).isEmpty();
    }

    @Test
    void put_sameTenantDifferentSegments_allRetrievable() {
        store.put(new Segment("s1", "t1", "a", "10.0.0.0/24"));
        store.put(new Segment("s2", "t1", "b", "10.1.0.0/24"));
        store.put(new Segment("s3", "t1", "c", "10.2.0.0/24"));

        assertThat(store.findByTenant("t1")).hasSize(3);
    }

    @Test
    void clear_onEmptyStore_isNoop() {
        store.clear();
        assertThat(store.findByTenant("t1")).isEmpty();
    }
}

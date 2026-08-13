package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Segment;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * H2 内嵌下验证 {@link JpaSegmentStore} 网段持久化与租户隔离（常规套件，无需 Docker）。
 * 真实 PostgreSQL 验证见 {@link JpaSegmentStoreTestcontainersTest}（ZT_E2E_PG=true 时跑）。
 */
@DataJpaTest
@Import(JpaSegmentStore.class)
@TestPropertySource(properties = "dlp.zerotrust.segment.provider=jpa")
class JpaSegmentStoreH2Test {

    @Autowired
    private SegmentStore segmentStore;

    @Test
    void putAndFindByTenant_isolatedByTenant() {
        segmentStore.put(new Segment("seg-1", "t1", "prod", "10.0.0.0/24"));
        segmentStore.put(new Segment("seg-2", "t1", "office", "10.0.1.0/24"));
        segmentStore.put(new Segment("seg-3", "t2", "other", "10.0.2.0/24"));

        assertThat(segmentStore.findByTenant("t1")).hasSize(2);
        assertThat(segmentStore.findByTenant("t2")).hasSize(1);
        assertThat(segmentStore.findByTenant("t3")).isEmpty();
    }

    @Test
    void put_isIdempotentUpdate() {
        segmentStore.put(new Segment("seg-x", "t1", "old", "10.0.0.0/24"));
        segmentStore.put(new Segment("seg-x", "t1", "new", "10.0.1.0/24"));
        assertThat(segmentStore.findByTenant("t1")).hasSize(1)
                .first().extracting(Segment::name).isEqualTo("new");
    }
}

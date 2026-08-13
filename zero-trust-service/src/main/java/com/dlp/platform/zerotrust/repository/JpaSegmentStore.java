package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Segment;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * PostgreSQL 版网段存储（design.md §7：网段配置落关系型）。
 * 激活：{@code dlp.zerotrust.segment.provider=jpa}（缺省回落 {@link InMemorySegmentStore}）。
 * 幂等 put：按 segmentId 唯一，存在则更新。
 */
@Component
@ConditionalOnMissingBean(SegmentStore.class)
@ConditionalOnProperty(prefix = "dlp.zerotrust.segment", name = "provider", havingValue = "jpa")
public class JpaSegmentStore implements SegmentStore {

    private final SegmentJpaRepository repo;

    public JpaSegmentStore(SegmentJpaRepository repo) {
        this.repo = repo;
    }

    @Override
    public void put(Segment s) {
        SegmentEntity e = repo.findById(s.segmentId()).orElseGet(SegmentEntity::new);
        e.setSegmentId(s.segmentId());
        e.setTenantId(s.tenantId());
        e.setName(s.name());
        e.setCidr(s.cidr());
        repo.save(e);
    }

    @Override
    public List<Segment> findByTenant(String tenantId) {
        return repo.findByTenantId(tenantId).stream().map(SegmentEntity::toDomain).toList();
    }
}

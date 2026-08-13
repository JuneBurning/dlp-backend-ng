package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Segment;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存版网段存储（默认兜底）。无 PostgreSQL 时使用；测试直接实例化（{@code new InMemorySegmentStore()}）。
 * 由 {@code dlp.zerotrust.segment.provider} 缺省（inmem/matchIfMissing）激活，与 {@link JpaSegmentStore} 互斥。
 */
@Component
@ConditionalOnMissingBean(SegmentStore.class)
@ConditionalOnProperty(prefix = "dlp.zerotrust.segment", name = "provider", havingValue = "inmem", matchIfMissing = true)
public class InMemorySegmentStore implements SegmentStore {

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<Segment>> byTenant = new ConcurrentHashMap<>();

    @Override
    public void put(Segment s) {
        byTenant.computeIfAbsent(s.tenantId(), t -> new CopyOnWriteArrayList<>()).add(s);
    }

    @Override
    public List<Segment> findByTenant(String tenantId) {
        return List.copyOf(byTenant.getOrDefault(tenantId, new CopyOnWriteArrayList<>()));
    }

    public void clear() {
        byTenant.clear();
    }
}

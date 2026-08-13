package com.dlp.platform.etl.repository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PostgreSQL 版运行历史存储。激活：{@code dlp.etl.run-store=jpa}（缺省回落 {@link InMemoryEtlRunStore}）。
 */
@Component
@ConditionalOnProperty(prefix = "dlp.etl", name = "run-store", havingValue = "jpa")
public class JpaEtlRunStore implements EtlRunStore {

    private final EtlRunJpaRepository repo;

    public JpaEtlRunStore(EtlRunJpaRepository repo) {
        this.repo = repo;
    }

    @Override
    public void save(EtlRun run) {
        repo.save(EtlRunEntity.of(run));
    }

    @Override
    public Map<String, Object> forTenant(String tenantId, Integer page, Integer pageSize) {
        List<EtlRun> items = repo.findByTenantId(tenantId).stream()
                .map(EtlRunEntity::toDomain)
                .toList();
        return InMemoryEtlRunStore.paginate(items, page, pageSize);
    }

    @Override
    public Map<String, Object> stats() {
        long total = repo.count();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("total", total);
        return m;
    }
}

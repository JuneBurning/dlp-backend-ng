package com.dlp.platform.etl.repository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * PostgreSQL 版源配置存储（design §4.1 PG 为配置强一致核心）。
 * 激活：{@code dlp.etl.config-store=jpa}（缺省回落 {@link InMemorySourceConfigStore}）。
 * register 按 id（tenantId|sourceType）主键 upsert；all 取全表（调度器周期遍历，租户量有限）。
 */
@Component
@ConditionalOnProperty(prefix = "dlp.etl", name = "config-store", havingValue = "jpa")
public class JpaSourceConfigStore implements SourceConfigStore {

    private final SourceConfigJpaRepository repo;

    public JpaSourceConfigStore(SourceConfigJpaRepository repo) {
        this.repo = repo;
    }

    @Override
    public void register(SourceConfig config) {
        repo.save(SourceConfigEntity.of(config));
    }

    @Override
    public List<SourceConfig> all() {
        return repo.findAll().stream().map(SourceConfigEntity::toDomain).toList();
    }

    @Override
    public List<SourceConfig> forTenant(String tenantId) {
        return repo.findByTenantId(tenantId).stream().map(SourceConfigEntity::toDomain).toList();
    }
}

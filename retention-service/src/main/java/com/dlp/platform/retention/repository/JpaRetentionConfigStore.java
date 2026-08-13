package com.dlp.platform.retention.repository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * PostgreSQL 版租户保留配置存储（design.md §4.1：PG 为配置强一致核心）。
 * 激活：{@code dlp.retention.config-store=jpa}（缺省回落 {@link InMemoryRetentionConfigStore}）。
 * register 按 tenantId 主键 upsert；all 取全表（调度器周期遍历，租户量有限）。
 */
@Component
@ConditionalOnMissingBean(RetentionConfigStore.class)
@ConditionalOnProperty(prefix = "dlp.retention", name = "config-store", havingValue = "jpa")
public class JpaRetentionConfigStore implements RetentionConfigStore {

    private final RetentionConfigJpaRepository repo;

    public JpaRetentionConfigStore(RetentionConfigJpaRepository repo) {
        this.repo = repo;
    }

    @Override
    public void register(RetentionConfig config) {
        repo.save(RetentionConfigEntity.of(config));
    }

    @Override
    public List<RetentionConfig> all() {
        return repo.findAll().stream().map(RetentionConfigEntity::toDomain).toList();
    }
}

package com.dlp.platform.retention.repository;

import java.util.List;

/**
 * 租户保留与分层配置存储抽象（design.md §6.5：保留策略需持久；§4.1 PG 为配置强一致核心）。
 * 由 platform-service createTenant 注册（或管理端配置）。
 * <p>实现：{@link InMemoryRetentionConfigStore}（默认）/ {@code JpaRetentionConfigStore}（{@code dlp.retention.config-store=jpa}）。
 */
public interface RetentionConfigStore {

    record RetentionConfig(String tenantId, Integer retentionDays, Integer hotDays, Integer warmDays) {
    }

    /** 登记/更新某租户保留配置（按 tenantId 幂等）。 */
    void register(RetentionConfig config);

    /** 列全部租户保留配置（调度器周期遍历）。 */
    List<RetentionConfig> all();
}

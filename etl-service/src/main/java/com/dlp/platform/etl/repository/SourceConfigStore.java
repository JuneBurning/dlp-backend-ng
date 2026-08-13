package com.dlp.platform.etl.repository;

import java.util.List;
import java.util.Map;

/**
 * 租户外部数据源配置存储抽象（仿 {@code RetentionConfigStore}）。
 * 由 {@code EtlScheduler} 周期遍历，按 (tenantId, sourceType) 幂等 upsert。
 * <p>实现：{@link InMemorySourceConfigStore}（默认）/ {@code JpaSourceConfigStore}（{@code dlp.etl.config-store=jpa}）。
 */
public interface SourceConfigStore {

    record SourceConfig(
            String tenantId,
            String sourceType,
            boolean enabled,
            Long pollIntervalMs,
            Map<String, String> connectionParams
    ) {
    }

    /** 登记/更新某租户某源配置（按 tenantId|sourceType 幂等）。 */
    void register(SourceConfig config);

    /** 列全部租户源配置（调度器周期遍历）。 */
    List<SourceConfig> all();

    /** 列某租户源配置。 */
    List<SourceConfig> forTenant(String tenantId);
}

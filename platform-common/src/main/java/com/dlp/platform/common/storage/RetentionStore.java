package com.dlp.platform.common.storage;

import java.time.Instant;

/**
 * 保留/清理接缝（Req 16）。按 tenantId 清理超过保留期的记录。
 * 抽象接缝：InMemoryEventStore 实现；真实实现对接 ClickHouse TTL / ES ILM。
 */
public interface RetentionStore {

    /** 清理某租户中时间早于 cutoff 的记录，返回清理条数。 */
    long purgeOlderThan(String tenantId, Instant cutoff);

    /** 统计某租户中时间早于 cutoff 的记录数。 */
    long countOlderThan(String tenantId, Instant cutoff);

    /** 将某租户中时间早于 cutoff 的记录迁移到目标层（hot/warm/cold），返回迁移条数（Req 16.3/16.4）。 */
    long migrateOlderThan(String tenantId, Instant cutoff, String targetTier);

    /** 查询某租户某记录当前所在层。 */
    String tierOf(String tenantId, String eventId);

    /** 统计某租户某层的记录数。 */
    long countByTier(String tenantId, String tier);
}

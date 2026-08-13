package com.dlp.platform.aidr.usage;

import java.time.Instant;

/**
 * AIDR 用量统计存储抽象（design.md §3.10：用量统计走 ClickHouse OLAP）。
 * 记录 AI 应用交互事件并按时间范围聚合统计。
 * <p>实现：{@link InMemoryUsageStore}（默认）/ {@code ClickHouseAidrUsageStore}（{@code dlp.aidr.usage-store=clickhouse}）。
 */
public interface AidrUsageStore {

    /** 记录一次用量事件。 */
    void record(UsageEvent event);

    /** 聚合 [from,to] 区间内的用量统计（to=null 表示至今）。 */
    UsageStats aggregate(String tenantId, Instant from, Instant to);
}

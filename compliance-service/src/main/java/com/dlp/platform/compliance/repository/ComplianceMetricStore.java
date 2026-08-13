package com.dlp.platform.compliance.repository;

import java.util.Map;

/**
 * 合规指标存储抽象（design.md §3.11：合规依赖 ClickHouse OLAP 聚合）。
 * 按租户聚合合规指标（Req 11.1/11.2）；聚合失败时抛异常（不返回部分指标）。
 * <p>实现：{@link InMemoryComplianceMetricStore}（默认）/ {@code ClickHouseComplianceMetricStore}（{@code dlp.compliance.metric-store=clickhouse}）。
 */
public interface ComplianceMetricStore {

    /** 登记某租户指标。 */
    void putMetrics(String tenantId, Map<String, Object> metrics);

    /** 聚合某租户指标；聚合不可用时抛异常（Req 11.2）。 */
    Map<String, Object> aggregate(String tenantId);
}

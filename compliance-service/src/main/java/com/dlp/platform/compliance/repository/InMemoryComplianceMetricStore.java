package com.dlp.platform.compliance.repository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版合规指标存储（默认兜底）。按 tenantId 存储指标；含 failing 标志模拟聚合/导出失败。
 * 激活：{@code dlp.compliance.metric-store=inmem}（缺省）。
 */
@Component
@ConditionalOnMissingBean(ComplianceMetricStore.class)
@ConditionalOnProperty(prefix = "dlp.compliance", name = "metric-store", havingValue = "inmem", matchIfMissing = true)
public class InMemoryComplianceMetricStore implements ComplianceMetricStore {

    private final ConcurrentHashMap<String, Map<String, Object>> metricsByTenant = new ConcurrentHashMap<>();
    private volatile boolean failing = false;

    @Override
    public void putMetrics(String tenantId, Map<String, Object> metrics) {
        metricsByTenant.put(tenantId, metrics);
    }

    @Override
    public Map<String, Object> aggregate(String tenantId) {
        if (failing) {
            throw new IllegalStateException("合规聚合数据不可用（模拟）");
        }
        return metricsByTenant.getOrDefault(tenantId, Map.of());
    }

    /** 供测试：模拟聚合失败（Req 11.2 路径）。 */
    public void setFailing(boolean failing) {
        this.failing = failing;
    }

    /** 测试便利：清空。 */
    public void clear() {
        metricsByTenant.clear();
        failing = false;
    }
}

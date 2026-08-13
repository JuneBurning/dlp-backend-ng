package com.dlp.platform.retention.repository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版租户保留配置存储（默认兜底）。
 * 激活：{@code dlp.retention.config-store=inmem}（缺省）。
 */
@Component
@ConditionalOnMissingBean(RetentionConfigStore.class)
@ConditionalOnProperty(prefix = "dlp.retention", name = "config-store", havingValue = "inmem", matchIfMissing = true)
public class InMemoryRetentionConfigStore implements RetentionConfigStore {

    private final ConcurrentHashMap<String, RetentionConfig> byTenant = new ConcurrentHashMap<>();

    @Override
    public void register(RetentionConfig config) {
        byTenant.put(config.tenantId(), config);
    }

    @Override
    public List<RetentionConfig> all() {
        return List.copyOf(byTenant.values());
    }

    /** 测试便利：清空。 */
    public void clear() {
        byTenant.clear();
    }
}

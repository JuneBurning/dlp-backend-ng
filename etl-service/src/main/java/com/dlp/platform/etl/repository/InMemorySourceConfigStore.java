package com.dlp.platform.etl.repository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版源配置存储（默认兜底）。激活：{@code dlp.etl.config-store=inmem}（缺省）。
 * <p>仅靠 {@code @ConditionalOnProperty}（inmem 与 jpa 互斥），不使用 {@code @ConditionalOnMissingBean}
 * ——后者在组件扫描的 @Component 上会自引用自身导致 bean 被跳过。
 */
@Component
@ConditionalOnProperty(prefix = "dlp.etl", name = "config-store", havingValue = "inmem", matchIfMissing = true)
public class InMemorySourceConfigStore implements SourceConfigStore {

    private final ConcurrentHashMap<String, SourceConfig> byKey = new ConcurrentHashMap<>();

    private static String key(String tenantId, String sourceType) {
        return tenantId + "|" + sourceType;
    }

    @Override
    public void register(SourceConfig config) {
        byKey.put(key(config.tenantId(), config.sourceType()), config);
    }

    @Override
    public List<SourceConfig> all() {
        return List.copyOf(byKey.values());
    }

    @Override
    public List<SourceConfig> forTenant(String tenantId) {
        return byKey.values().stream().filter(c -> c.tenantId().equals(tenantId)).toList();
    }

    /** 测试便利：清空。 */
    public void clear() {
        byKey.clear();
    }

    /** 测试便利：按 (tenantId, sourceType) 查。 */
    public Map<String, SourceConfig> raw() {
        return Map.copyOf(byKey);
    }
}

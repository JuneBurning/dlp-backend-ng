package com.dlp.platform.soar.repository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版触发幂等存储（默认兜底）。无 Redis 时使用；测试直接实例化。
 * 由 {@code dlp.soar.idempotency.provider} 缺省（inmem/matchIfMissing）激活，与 {@link RedisIdempotencyStore} 互斥。
 */
@Component
@ConditionalOnMissingBean(IdempotencyStore.class)
@ConditionalOnProperty(prefix = "dlp.soar.idempotency", name = "provider", havingValue = "inmem", matchIfMissing = true)
public class InMemoryIdempotencyStore implements IdempotencyStore {

    private final ConcurrentHashMap<String, String> byKey = new ConcurrentHashMap<>();

    @Override
    public Optional<String> existingJobId(String tenantId, String playbookId, String incidentId) {
        return Optional.ofNullable(byKey.get(key(tenantId, playbookId, incidentId)));
    }

    @Override
    public void remember(String tenantId, String playbookId, String incidentId, String jobId) {
        byKey.put(key(tenantId, playbookId, incidentId), jobId);
    }

    public void clear() {
        byKey.clear();
    }

    private static String key(String tenantId, String playbookId, String incidentId) {
        return tenantId + ":" + playbookId + ":" + incidentId;
    }
}

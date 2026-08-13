package com.dlp.platform.soar.repository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Redis 版触发幂等存储（design.md §8: Redis 队列/幂等）。
 * 激活：{@code dlp.soar.idempotency.provider=redis}（缺省回落 {@link InMemoryIdempotencyStore}）。
 * key = {@code soar:idem:{tenant}:{playbook}:{incident}} → jobId，TTL 24h（告警重试窗口）。
 */
@Component
@ConditionalOnMissingBean(IdempotencyStore.class)
@ConditionalOnProperty(prefix = "dlp.soar.idempotency", name = "provider", havingValue = "redis")
public class RedisIdempotencyStore implements IdempotencyStore {

    private static final Logger log = LoggerFactory.getLogger(RedisIdempotencyStore.class);
    private static final String KEY_PREFIX = "soar:idem:";
    private static final Duration TTL = Duration.ofHours(24);

    private final StringRedisTemplate redis;

    public RedisIdempotencyStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<String> existingJobId(String tenantId, String playbookId, String incidentId) {
        try {
            return Optional.ofNullable(redis.opsForValue().get(key(tenantId, playbookId, incidentId)));
        } catch (Exception e) {
            log.warn("Redis 幂等读取失败 {}/{}/{}: {}", tenantId, playbookId, incidentId, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void remember(String tenantId, String playbookId, String incidentId, String jobId) {
        try {
            redis.opsForValue().set(key(tenantId, playbookId, incidentId), jobId, TTL);
        } catch (Exception e) {
            log.warn("Redis 幂等写入失败 {}/{}/{}: {}", tenantId, playbookId, incidentId, e.getMessage());
        }
    }

    private static String key(String tenantId, String playbookId, String incidentId) {
        return KEY_PREFIX + tenantId + ":" + playbookId + ":" + incidentId;
    }
}

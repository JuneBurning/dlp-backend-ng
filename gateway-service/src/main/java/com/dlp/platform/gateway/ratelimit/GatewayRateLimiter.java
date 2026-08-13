package com.dlp.platform.gateway.ratelimit;

import com.dlp.platform.common.ratelimit.RedisTokenBucket;
import com.dlp.platform.gateway.config.GatewayProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 网关分布式令牌桶限流器（生产级，Redis 原子实现）。委托共享 {@link RedisTokenBucket}，
 * 与 ingest-gateway 同源。多副本网关共享 Redis 配额，避免单机各自计数导致实际配额翻 N 倍。
 *
 * <p>返回值约定：{@code 0} 放行；{@code >0} 建议重试等待秒数。{@code null/blank} tenant 返回 0
 * （交由 {@code TenantContextFilter} 拦在更前）。
 */
@Component
public class GatewayRateLimiter {

    private final RedisTokenBucket bucket;

    public GatewayRateLimiter(StringRedisTemplate redis, GatewayProperties props) {
        this.bucket = new RedisTokenBucket(redis, "gateway:rl:",
                props.rateLimitCapacity(), props.rateLimitRefillPerSec());
    }

    /** 返回 0 表示放行；>0 表示限流及建议重试等待秒数。 */
    public long tryAcquire(String tenantId) {
        return bucket.tryAcquire(tenantId);
    }
}

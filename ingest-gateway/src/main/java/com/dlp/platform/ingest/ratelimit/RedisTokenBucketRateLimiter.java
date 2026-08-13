package com.dlp.platform.ingest.ratelimit;

import com.dlp.platform.common.ratelimit.RedisTokenBucket;
import com.dlp.platform.ingest.config.IngestProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis 分布式令牌桶限流器（生产级）。替代原 {@code InMemoryTokenBucketRateLimiter}（单机 ConcurrentHashMap）：
 * 多副本共享 Redis 配额。委托共享 {@link RedisTokenBucket}，与 gateway-service 同源。
 *
 * <p>Redis 不可用时降级放行（见 {@link RedisTokenBucket}），避免限流设施故障拖垮采集流量。
 */
@Component
public class RedisTokenBucketRateLimiter implements RateLimiter {

    private final RedisTokenBucket bucket;

    public RedisTokenBucketRateLimiter(StringRedisTemplate redis, IngestProperties props) {
        this.bucket = new RedisTokenBucket(redis, "ingest:rl:",
                props.rateLimitCapacity(), props.rateLimitRefillPerSec());
    }

    @Override
    public RateLimitResult tryAcquire(String key) {
        long retry = bucket.tryAcquire(key);
        return retry == 0 ? RateLimitResult.permitted() : RateLimitResult.denied(retry);
    }
}

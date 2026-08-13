package com.dlp.platform.ingest.ratelimit;

/**
 * 限流器（Redis 令牌桶抽象，Req 1.8）。
 * 当某租户上报速率超过阈值时拒绝并返回建议重试等待时长。
 * 抽象接缝：内存实现为默认兜底，真实实现对接 Redis。
 */
public interface RateLimiter {

    /** 尝试为某 key（通常为 tenantId）获取一个令牌。 */
    RateLimitResult tryAcquire(String key);
}

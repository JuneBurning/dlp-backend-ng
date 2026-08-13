package com.dlp.platform.ingest.ratelimit;

/**
 * 限流判定结果。allowed=true 放行；false 时 retryAfterSeconds 为建议重试等待秒数（Req 1.8）。
 */
public record RateLimitResult(boolean allowed, long retryAfterSeconds) {

    public static RateLimitResult permitted() {
        return new RateLimitResult(true, 0);
    }

    public static RateLimitResult denied(long retryAfterSeconds) {
        return new RateLimitResult(false, Math.max(1, retryAfterSeconds));
    }
}

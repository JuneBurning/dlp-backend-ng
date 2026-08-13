package com.dlp.platform.ingest.ratelimit;

import com.dlp.platform.ingest.config.IngestProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ingest Redis 分布式限流器测试。Testcontainers 起真实 Redis，验证原子令牌桶：
 * 超阈值返回重试等待、不同 key 独立分桶、null key 跳过。无 Docker 时自动跳过。
 */
@Testcontainers(disabledWithoutDocker = true)
class RedisTokenBucketRateLimiterTest {

    @Container
    static final GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    private static StringRedisTemplate redisTemplate;
    private static RedisTokenBucketRateLimiter limiter;

    @BeforeAll
    static void startRedis() {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(redis.getHost(), redis.getMappedPort(6379));
        LettuceConnectionFactory factory = new LettuceConnectionFactory(config);
        factory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(factory);
        redisTemplate.afterPropertiesSet();
        // capacity=1, refill=1/s —— 便于触发超阈值
        limiter = new RedisTokenBucketRateLimiter(redisTemplate,
                new IngestProperties(10000, 10_485_760, 1, 1, 86400));
    }

    @AfterAll
    static void closeFactory() {
        if (redisTemplate != null && redisTemplate.getConnectionFactory() instanceof AutoCloseable c) {
            try { c.close(); } catch (Exception ignored) { }
        }
    }

    @BeforeEach
    void cleanKeys() {
        redisTemplate.delete(redisTemplate.keys("ingest:rl:*"));
    }

    @Test
    void overThreshold_deniedWithRetryAfter() {
        assertThat(limiter.tryAcquire("t1").allowed()).isTrue();   // 首个令牌：放行
        RateLimitResult r = limiter.tryAcquire("t1");              // 桶空：限流
        assertThat(r.allowed()).isFalse();
        assertThat(r.retryAfterSeconds()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void isolatedByKey() {
        assertThat(limiter.tryAcquire("t1").allowed()).isTrue();
        assertThat(limiter.tryAcquire("t2").allowed()).isTrue();    // t2 独立桶
        assertThat(limiter.tryAcquire("t1").allowed()).isFalse();
    }

    @Test
    void nullKey_skipped() {
        assertThat(limiter.tryAcquire(null).allowed()).isTrue();
        assertThat(limiter.tryAcquire("").allowed()).isTrue();
    }
}

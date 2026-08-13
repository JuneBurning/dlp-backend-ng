package com.dlp.platform.gateway.ratelimit;

import com.dlp.platform.gateway.config.GatewayProperties;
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

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关分布式限流器测试。用 Testcontainers 起真实 Redis，验证原子令牌桶：
 * 超阈值返回重试等待、不同租户独立分桶、null 租户跳过。
 * 无 Docker 时自动跳过（disabledWithoutDocker）。
 */
@Testcontainers(disabledWithoutDocker = true)
class GatewayRateLimiterTest {

    @Container
    static final GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    private static StringRedisTemplate redisTemplate;
    private static GatewayRateLimiter limiter;

    @BeforeAll
    static void startRedis() {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(redis.getHost(), redis.getMappedPort(6379));
        LettuceConnectionFactory factory = new LettuceConnectionFactory(config);
        factory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(factory);
        redisTemplate.afterPropertiesSet();
        // capacity=1, refill=1/s —— 便于触发超阈值
        limiter = new GatewayRateLimiter(redisTemplate,
                new GatewayProperties(1, 1, Map.of(), 0, 0, 0, 0, null));
    }

    @AfterAll
    static void closeFactory() {
        if (redisTemplate != null && redisTemplate.getConnectionFactory() instanceof AutoCloseable c) {
            try { c.close(); } catch (Exception ignored) { }
        }
    }

    @BeforeEach
    void cleanKeys() {
        redisTemplate.delete(redisTemplate.keys("gateway:rl:*"));
    }

    @Test
    void overThreshold_deniedWithRetryAfter() {
        assertThat(limiter.tryAcquire("t1")).isZero();   // 首个令牌：放行
        long retry = limiter.tryAcquire("t1");           // 桶空：限流
        assertThat(retry).isGreaterThanOrEqualTo(1);
    }

    @Test
    void isolatedByTenant() {
        assertThat(limiter.tryAcquire("t1")).isZero();
        assertThat(limiter.tryAcquire("t2")).isZero();    // t2 独立桶
        assertThat(limiter.tryAcquire("t1")).isGreaterThanOrEqualTo(1);
    }

    @Test
    void nullTenant_skipped() {
        assertThat(limiter.tryAcquire(null)).isZero();    // 交由 TenantContextFilter
        assertThat(limiter.tryAcquire("")).isZero();
    }
}

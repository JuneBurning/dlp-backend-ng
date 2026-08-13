package com.dlp.platform.common.ratelimit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RedisTokenBucket} 单元测试：tryAcquire 放行/拒绝/Redis 异常降级放行/空白 key/未启用配置。
 * StringRedisTemplate 为外部依赖，用 Mockito 模拟。
 */
@ExtendWith(MockitoExtension.class)
class RedisTokenBucketTest {

    @Mock
    private StringRedisTemplate redis;

    @Test
    void tryAcquireAllowedWhenRedisReturnsZero() {
        RedisTokenBucket bucket = new RedisTokenBucket(redis, "rl:", 10, 5);
        when(redis.execute(any(), anyList(), any(), any(), any(), any()))
                .thenReturn(0L);

        assertThat(bucket.tryAcquire("user-1")).isZero();
    }

    @Test
    void tryAcquireDeniedReturnsRetrySeconds() {
        RedisTokenBucket bucket = new RedisTokenBucket(redis, "rl:", 10, 5);
        when(redis.execute(any(), anyList(), any(), any(), any(), any()))
                .thenReturn(3L);

        assertThat(bucket.tryAcquire("user-1")).isEqualTo(3L);
    }

    @Test
    void redisExceptionDegradesToAllow() {
        RedisTokenBucket bucket = new RedisTokenBucket(redis, "rl:", 10, 5);
        when(redis.execute(any(), anyList(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("connection refused"));

        // Redis 不可用时降级放行（不因限流设施故障拖垮全部流量）
        assertThat(bucket.tryAcquire("user-1")).isZero();
    }

    @Test
    void nullKeyReturnsZeroWithoutCallingRedis() {
        RedisTokenBucket bucket = new RedisTokenBucket(redis, "rl:", 10, 5);
        assertThat(bucket.tryAcquire(null)).isZero();
        verify(redis, never()).execute(any(), anyList(), any(), any(), any(), any());
    }

    @Test
    void blankKeyReturnsZeroWithoutCallingRedis() {
        RedisTokenBucket bucket = new RedisTokenBucket(redis, "rl:", 10, 5);
        assertThat(bucket.tryAcquire("   ")).isZero();
        verify(redis, never()).execute(any(), anyList(), any(), any(), any(), any());
    }

    @Test
    void zeroCapacityReturnsZeroWithoutCallingRedis() {
        RedisTokenBucket bucket = new RedisTokenBucket(redis, "rl:", 0, 5);
        assertThat(bucket.tryAcquire("user-1")).isZero();
        verify(redis, never()).execute(any(), anyList(), any(), any(), any(), any());
    }

    @Test
    void zeroRefillReturnsZeroWithoutCallingRedis() {
        RedisTokenBucket bucket = new RedisTokenBucket(redis, "rl:", 10, 0);
        assertThat(bucket.tryAcquire("user-1")).isZero();
        verify(redis, never()).execute(any(), anyList(), any(), any(), any(), any());
    }

    @Test
    void nullRedisReturnDegradesToAllow() {
        RedisTokenBucket bucket = new RedisTokenBucket(redis, "rl:", 10, 5);
        when(redis.execute(any(), anyList(), any(), any(), any(), any()))
                .thenReturn(null);

        assertThat(bucket.tryAcquire("user-1")).isZero();
    }

    @Test
    void keyIsPrefixedWithKeyPrefix() {
        RedisTokenBucket bucket = new RedisTokenBucket(redis, "rl:", 10, 5);
        when(redis.execute(any(), anyList(), any(), any(), any(), any()))
                .thenReturn(0L);

        bucket.tryAcquire("user-1");
        // 验证传入的 keys 列表首元素是 rl:user-1
        var captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(redis).execute(any(), captor.capture(),
                any(), any(), any(), any());
        assertThat(captor.getValue()).containsExactly("rl:user-1");
    }
}

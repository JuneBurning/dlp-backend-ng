package com.dlp.platform.soar.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Redis 幂等存储单元测试（mock StringRedisTemplate）。覆盖 existingJobId 命中/未命中/异常降级空，
 * remember 写入带 24h TTL，key 形如 soar:idem:{tenant}:{playbook}:{incident}。
 */
@ExtendWith(MockitoExtension.class)
class RedisIdempotencyStoreTest {

    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> valueOps;

    private RedisIdempotencyStore store;

    @BeforeEach
    void setup() {
        store = new RedisIdempotencyStore(redis);
    }

    @Test
    void existingJobId_hit_returnsJobId() {
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("soar:idem:t1:pb1:inc1")).thenReturn("job-1");
        assertThat(store.existingJobId("t1", "pb1", "inc1")).contains("job-1");
    }

    @Test
    void existingJobId_miss_returnsEmpty() {
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("soar:idem:t1:pb1:inc1")).thenReturn(null);
        assertThat(store.existingJobId("t1", "pb1", "inc1")).isEmpty();
    }

    @Test
    void existingJobId_redisThrows_degradesToEmpty() {
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenThrow(new RuntimeException("conn refused"));
        assertThat(store.existingJobId("t1", "pb1", "inc1")).isEmpty();
    }

    @Test
    void remember_setsValueWith24hTtl() {
        when(redis.opsForValue()).thenReturn(valueOps);
        store.remember("t1", "pb1", "inc1", "job-1");
        verify(valueOps).set(eq("soar:idem:t1:pb1:inc1"), eq("job-1"), eq(Duration.ofHours(24)));
    }

    @Test
    void remember_redisThrows_swallowed() {
        when(redis.opsForValue()).thenReturn(valueOps);
        doThrow(new RuntimeException("conn refused")).when(valueOps)
                .set(anyString(), anyString(), any(Duration.class));
        store.remember("t1", "pb1", "inc1", "job-1");
        // 不向上抛
        Optional<String> after = store.existingJobId("t1", "pb1", "inc1");
        assertThat(after).isEmpty();
    }
}

package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Session;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RedisSessionStore} 单测：create/get happy/miss/redis-exception 降级/TTL。
 * Redis 依赖全部 mock，不触碰真实对象。
 */
@ExtendWith(MockitoExtension.class)
class RedisSessionStoreTest {

    private static final String KEY_PREFIX = "zt:session:";

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> valueOps;

    private ObjectMapper mapper;
    private RedisSessionStore store;

    @BeforeEach
    void setup() {
        mapper = new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        store = new RedisSessionStore(redis, mapper);
    }

    private Session activeSession(String id, String tenant, Instant expiresAt) {
        return new Session(id, tenant, "subject", expiresAt, true);
    }

    @Test
    void put_happy_writesJsonWithCorrectKeyAndTtl() {
        Instant expiresAt = Instant.now().plusSeconds(1800);
        Session s = activeSession("s1", "t1", expiresAt);
        when(redis.opsForValue()).thenReturn(valueOps);

        store.put(s);

        String expectedKey = KEY_PREFIX + "t1:s1";
        verify(valueOps).set(eq(expectedKey), anyString(), any(Duration.class));
    }

    @Test
    void put_futureExpiry_ttlIsPositiveDuration() {
        Instant expiresAt = Instant.now().plusSeconds(600);
        Session s = activeSession("s1", "t1", expiresAt);
        when(redis.opsForValue()).thenReturn(valueOps);

        store.put(s);

        org.mockito.ArgumentCaptor<Duration> ttlCaptor = org.mockito.ArgumentCaptor.forClass(Duration.class);
        verify(valueOps).set(anyString(), anyString(), ttlCaptor.capture());
        Duration ttl = ttlCaptor.getValue();
        assertThat(ttl).isNotNull();
        assertThat(ttl.getSeconds()).isBetween(580L, 600L);
    }

    @Test
    void put_nullExpiry_ttlDefaultsToOneHour() {
        Session s = new Session("s1", "t1", "subject", null, true);
        when(redis.opsForValue()).thenReturn(valueOps);

        store.put(s);

        org.mockito.ArgumentCaptor<Duration> ttlCaptor = org.mockito.ArgumentCaptor.forClass(Duration.class);
        verify(valueOps).set(anyString(), anyString(), ttlCaptor.capture());
        assertThat(ttlCaptor.getValue()).isEqualTo(Duration.ofHours(1));
    }

    @Test
    void put_pastExpiry_ttlDefaultsToOneHour() {
        Instant pastExpiry = Instant.now().minusSeconds(120);
        Session s = activeSession("s1", "t1", pastExpiry);
        when(redis.opsForValue()).thenReturn(valueOps);

        store.put(s);

        org.mockito.ArgumentCaptor<Duration> ttlCaptor = org.mockito.ArgumentCaptor.forClass(Duration.class);
        verify(valueOps).set(anyString(), anyString(), ttlCaptor.capture());
        assertThat(ttlCaptor.getValue()).isEqualTo(Duration.ofHours(1));
    }

    @Test
    void put_redisException_degradesSilentlyNoThrow() {
        Session s = activeSession("s1", "t1", Instant.now().plusSeconds(600));
        when(redis.opsForValue()).thenThrow(new RuntimeException("redis down"));

        // must not throw
        store.put(s);

        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void findById_happy_returnsDeserializedSession() throws Exception {
        Session s = activeSession("s1", "t1", Instant.now().plusSeconds(600));
        String json = mapper.writeValueAsString(s);
        String expectedKey = KEY_PREFIX + "t1:s1";
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(expectedKey)).thenReturn(json);

        Optional<Session> result = store.findById("t1", "s1");

        assertThat(result).isPresent();
        assertThat(result.get().sessionId()).isEqualTo("s1");
        assertThat(result.get().tenantId()).isEqualTo("t1");
        assertThat(result.get().subject()).isEqualTo("subject");
    }

    @Test
    void findById_miss_returnsEmpty() {
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(KEY_PREFIX + "t1:s1")).thenReturn(null);

        Optional<Session> result = store.findById("t1", "s1");

        assertThat(result).isEmpty();
    }

    @Test
    void findById_redisException_degradesToEmpty() {
        when(redis.opsForValue()).thenThrow(new RuntimeException("redis down"));

        Optional<Session> result = store.findById("t1", "s1");

        assertThat(result).isEmpty();
    }

    @Test
    void findById_tenantMismatch_returnsEmpty() throws Exception {
        // JSON contains tenant "t-other" but lookup is for "t1"
        Session other = activeSession("s1", "t-other", Instant.now().plusSeconds(600));
        String json = mapper.writeValueAsString(other);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(KEY_PREFIX + "t1:s1")).thenReturn(json);

        Optional<Session> result = store.findById("t1", "s1");

        assertThat(result).isEmpty();
    }

    @Test
    void put_keyContainsTenantAndSessionId() {
        Session s = activeSession("sess-99", "tenant-7", Instant.now().plusSeconds(600));
        when(redis.opsForValue()).thenReturn(valueOps);

        store.put(s);

        org.mockito.ArgumentCaptor<String> keyCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(valueOps).set(keyCaptor.capture(), anyString(), any(Duration.class));
        assertThat(keyCaptor.getValue()).isEqualTo(KEY_PREFIX + "tenant-7:sess-99");
    }
}

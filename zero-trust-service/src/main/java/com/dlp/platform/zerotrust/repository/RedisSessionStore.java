package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Session;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Redis 版信任会话存储（design.md §7：信任分/会话缓存走 Redis，会话天然短 TTL）。
 * 激活：{@code dlp.zerotrust.session.provider=redis}（缺省回落 {@link InMemorySessionStore}）。
 * key = {@code zt:session:{tenantId}:{sessionId}}，value = Session JSON。
 * TTL：expiresAt 在未来则按到期时长；否则 1 小时兜底（避免永久泄漏，同时保留 findById 供 isValid 校验）。
 */
@Component
@ConditionalOnMissingBean(SessionStore.class)
@ConditionalOnProperty(prefix = "dlp.zerotrust.session", name = "provider", havingValue = "redis")
public class RedisSessionStore implements SessionStore {

    private static final Logger log = LoggerFactory.getLogger(RedisSessionStore.class);
    private static final String KEY_PREFIX = "zt:session:";

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public RedisSessionStore(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    @Override
    public void put(Session s) {
        try {
            String key = key(s.tenantId(), s.sessionId());
            String json = mapper.writeValueAsString(s);
            Duration ttl = ttlFor(s);
            redis.opsForValue().set(key, json, ttl);
        } catch (Exception e) {
            log.warn("Redis 会话写入失败 sessionId={}: {}", s.sessionId(), e.getMessage());
        }
    }

    @Override
    public Optional<Session> findById(String tenantId, String sessionId) {
        try {
            String json = redis.opsForValue().get(key(tenantId, sessionId));
            if (json == null) {
                return Optional.empty();
            }
            Session s = mapper.readValue(json, Session.class);
            // 二次校验 tenantId 归属（key 已含 tenantId，防御性）
            return s.tenantId().equals(tenantId) ? Optional.of(s) : Optional.empty();
        } catch (Exception e) {
            log.warn("Redis 会话读取失败 sessionId={}: {}", sessionId, e.getMessage());
            return Optional.empty();
        }
    }

    private static String key(String tenantId, String sessionId) {
        return KEY_PREFIX + tenantId + ":" + sessionId;
    }

    private static Duration ttlFor(Session s) {
        if (s.expiresAt() != null) {
            Duration d = Duration.between(Instant.now(), s.expiresAt());
            if (!d.isNegative() && !d.isZero()) {
                return d;
            }
        }
        return Duration.ofHours(1);
    }
}

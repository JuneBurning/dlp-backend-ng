package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Session;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版会话存储（默认兜底）。无 Redis 时使用；测试直接实例化。
 * 由 {@code dlp.zerotrust.session.provider} 缺省（inmem/matchIfMissing）激活，与 {@link RedisSessionStore} 互斥。
 */
@Component
@ConditionalOnMissingBean(SessionStore.class)
@ConditionalOnProperty(prefix = "dlp.zerotrust.session", name = "provider", havingValue = "inmem", matchIfMissing = true)
public class InMemorySessionStore implements SessionStore {

    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();

    @Override
    public void put(Session s) {
        sessions.put(s.sessionId(), s);
    }

    @Override
    public Optional<Session> findById(String tenantId, String sessionId) {
        return Optional.ofNullable(sessions.get(sessionId))
                .filter(s -> s.tenantId().equals(tenantId));
    }

    public void clear() {
        sessions.clear();
    }
}

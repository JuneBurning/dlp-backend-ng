package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Session;

import java.util.Optional;

/**
 * 信任会话存储接缝（design.md §7：信任分/会话缓存）。内存实现为默认兜底（测试），
 * 真实实现对接 Redis（dlp.zerotrust.session.provider=redis，会话天然短 TTL）。
 */
public interface SessionStore {

    /** 写入/更新会话。 */
    void put(Session s);

    /** 按 tenantId + sessionId 查会话。 */
    Optional<Session> findById(String tenantId, String sessionId);
}

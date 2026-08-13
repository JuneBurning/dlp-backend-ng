package com.dlp.platform.platformmgmt.auth.service.sms;

/**
 * SMS 验证码存储（gated + 内存兜底）。
 * 默认 {@link InMemorySmsCodeStore}（ConcurrentHashMap + 过期清理）；Redis 实现可作后续扩展（与本仓无 Redis 依赖的取舍一致）。
 */
public interface SmsCodeStore {

    /**
     * 存储 mfaToken→code，TTL=expireSeconds；限频 sendIntervalSeconds（同 mfaToken 在窗口内只能发一次）。
     * 超频抛 IllegalStateException。
     */
    void store(String mfaToken, String code, int expireSeconds, int sendIntervalSeconds);

    /**
     * 校验码：命中且未过期则消费（移除）并返回 true；否则返回 false。
     */
    boolean verify(String mfaToken, String code, int expireSeconds);
}

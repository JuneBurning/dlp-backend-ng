package com.dlp.platform.platformmgmt.auth.service.sms;

import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.api.ErrorCode;

import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存 SMS 验证码存储（默认兜底）。
 * key=mfaToken，value=Entry{code, expiresAt, lastSentAt}。无 Redis 依赖，单实例可用；
 * 多实例部署下应替换为 RedisSmsCodeStore（未实现，留作扩展）。
 * 由 {@link SmsConfiguration} 注册为 @Bean。
 */
public class InMemorySmsCodeStore implements SmsCodeStore {

    private final ConcurrentHashMap<String, Entry> map = new ConcurrentHashMap<>();

    @Override
    public synchronized void store(String mfaToken, String code, int expireSeconds, int sendIntervalSeconds) {
        Instant now = Instant.now();
        Entry existing = map.get(mfaToken);
        if (existing != null && existing.lastSentAt != null
                && existing.lastSentAt.plusSeconds(sendIntervalSeconds).isAfter(now)) {
            throw new PlatformException(ErrorCode.RATE_LIMITED, "发送过于频繁，请稍后重试");
        }
        map.put(mfaToken, new Entry(code, now.plusSeconds(expireSeconds), now));
        // 顺手清理过期项，避免无界增长
        Iterator<Map.Entry<String, Entry>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().expiresAt.isBefore(now)) {
                it.remove();
            }
        }
    }

    @Override
    public synchronized boolean verify(String mfaToken, String code, int expireSeconds) {
        Entry e = map.get(mfaToken);
        if (e == null) {
            return false;
        }
        if (e.expiresAt.isBefore(Instant.now())) {
            map.remove(mfaToken);
            return false;
        }
        if (e.code.equals(code)) {
            map.remove(mfaToken);
            return true;
        }
        return false;
    }

    private record Entry(String code, Instant expiresAt, Instant lastSentAt) {
    }
}

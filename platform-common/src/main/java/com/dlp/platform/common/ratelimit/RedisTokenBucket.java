package com.dlp.platform.common.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

/**
 * Redis 原子令牌桶限流器（gateway 与 ingest 共享，同源）。替代各服务原单机 ConcurrentHashMap 桶：
 * 多副本共享 Redis 配额，避免单机各自计数导致实际配额翻 N 倍。
 *
 * <p>用 Lua 脚本在 Redis 侧原子地「按时间补充令牌 → 判定 → 扣减」，避免读改写竞态。
 * Key: {@code {keyPrefix}{key}}，存 {@code tokens, last}（上次填充纳秒）。
 *
 * <p>返回值：{@code 0} 放行；{@code >0} 建议重试等待秒数。{@code null/blank} key 返回 0
 * （交由上游过滤器拦在更前）。Redis 不可用时降级放行（避免限流设施故障拖垮全部流量），记录告警。
 *
 * <p>本类位于 platform-common，但 Redis 依赖为 provided——仅在 gateway/ingest-gateway
 * 各自引入 spring-boot-starter-data-redis 的运行期可用；其他服务不引入 redis 即不加载本类。
 */
public class RedisTokenBucket {

    private static final Logger log = LoggerFactory.getLogger(RedisTokenBucket.class);

    /**
     * KEYS[1] = 桶 key；ARGV[1] = capacity；ARGV[2] = refillPerSec；
     * ARGV[3] = nowNanos；ARGV[4] = keyTtlNanos（key 过期上限，避免残留）。
     * 返回：0 放行；>0 建议重试等待秒数。
     */
    public static final String LUA = """
            local capacity = tonumber(ARGV[1])
            local refill = tonumber(ARGV[2])
            local now = tonumber(ARGV[3])
            local ttl = tonumber(ARGV[4])
            local key = KEYS[1]
            local state = redis.call('HMGET', key, 'tokens', 'last')
            local tokens = tonumber(state[1])
            local last = tonumber(state[2])
            if tokens == nil then
                tokens = capacity
                last = now
            end
            -- 按经过时间补充
            local elapsed = now - last
            if elapsed < 0 then elapsed = 0 end
            local refillSeconds = elapsed / 1000000000.0
            tokens = math.min(capacity, tokens + refillSeconds * refill)
            if tokens >= 1.0 then
                tokens = tokens - 1.0
                redis.call('HSET', key, 'tokens', tostring(tokens), 'last', tostring(now))
                redis.call('EXPIRE', key, math.ceil(ttl / 1000000000.0))
                return 0
            else
                -- 需要等待多少秒才能凑够 1 个令牌
                local need = 1.0 - tokens
                local wait = math.ceil(need / refill)
                if wait < 1 then wait = 1 end
                -- 仍刷新桶状态（补充已计入），避免下次重复计算长间隔
                redis.call('HSET', key, 'tokens', tostring(tokens), 'last', tostring(now))
                redis.call('EXPIRE', key, math.ceil(ttl / 1000000000.0))
                return wait
            end
            """;

    private static final RedisScript<Long> SCRIPT = new DefaultRedisScript<>(LUA, Long.class);

    private final StringRedisTemplate redis;
    private final String keyPrefix;
    private final int capacity;
    private final double refillPerSecond;

    public RedisTokenBucket(StringRedisTemplate redis, String keyPrefix, int capacity, int refillPerSecond) {
        this.redis = redis;
        this.keyPrefix = keyPrefix;
        this.capacity = capacity;
        this.refillPerSecond = refillPerSecond;
    }

    /** 返回 0 表示放行；>0 表示限流及建议重试等待秒数。 */
    public long tryAcquire(String key) {
        if (key == null || key.isBlank()) {
            return 0; // 无 key 交由上游过滤器处理
        }
        if (refillPerSecond <= 0 || capacity <= 0) {
            return 0; // 配置未启用限流
        }
        String k = keyPrefix + key;
        long now = System.nanoTime();
        // key 最长存活 = 装满一个桶所需时间，避免长期不活跃的桶残留
        long ttlNanos = (long) Math.ceil(capacity / refillPerSecond) * 1_000_000_000L;
        try {
            Long retry = redis.execute(SCRIPT, List.of(k),
                    String.valueOf(capacity), String.valueOf(refillPerSecond),
                    String.valueOf(now), String.valueOf(ttlNanos));
            return retry == null ? 0 : retry;
        } catch (Exception e) {
            log.warn("Redis 限流执行失败，本次放行：key={}, err={}", key, e.toString());
            return 0;
        }
    }
}

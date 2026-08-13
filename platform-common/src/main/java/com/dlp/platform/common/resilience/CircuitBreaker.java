package com.dlp.platform.common.resilience;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 熔断器（Req 18.4/18.5）。连续失败达阈值后打开，冷却期内拒绝请求；
 * 冷却到期进入半开，探测成功则闭合、失败则重新打开。
 */
public class CircuitBreaker {

    private final int threshold;
    private final long cooldownMs;
    private final AtomicInteger failures = new AtomicInteger();
    private final AtomicLong openUntil = new AtomicLong(0);

    public CircuitBreaker(int threshold, long cooldownMs) {
        this.threshold = threshold;
        this.cooldownMs = cooldownMs;
    }

    /** 冷却期内拒绝请求（返回 false）；否则允许（返回 true）。 */
    public boolean allowRequest() {
        long until = openUntil.get();
        return until <= 0 || System.currentTimeMillis() >= until;
    }

    public void recordSuccess() {
        failures.set(0);
        openUntil.set(0);
    }

    public void recordFailure() {
        if (failures.incrementAndGet() >= threshold) {
            openUntil.set(System.currentTimeMillis() + cooldownMs);
        }
    }

    public boolean isOpen() {
        long until = openUntil.get();
        return until > 0 && System.currentTimeMillis() < until;
    }

    public int failureCount() {
        return failures.get();
    }

    public void reset() {
        failures.set(0);
        openUntil.set(0);
    }
}

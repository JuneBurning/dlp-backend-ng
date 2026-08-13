package com.dlp.platform.common.resilience;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 内存健康检查器（默认兜底）。每依赖跟踪连续失败数；连续 3 次失败判为不健康。
 * 由 PlatformCommonAutoConfiguration 注册为 bean。
 */
public class InMemoryHealthChecker implements HealthChecker {

    private static final int FAILURE_THRESHOLD = 3;

    private final ConcurrentHashMap<String, AtomicInteger> consecutiveFailures = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Boolean> unhealthy = new ConcurrentHashMap<>();

    @Override
    public boolean record(String dependency, boolean healthy) {
        AtomicInteger f = consecutiveFailures.computeIfAbsent(dependency, k -> new AtomicInteger());
        if (healthy) {
            f.set(0);
            unhealthy.remove(dependency);
            return true;
        }
        if (f.incrementAndGet() >= FAILURE_THRESHOLD) {
            unhealthy.put(dependency, true);
        }
        return false;
    }

    @Override
    public boolean isHealthy(String dependency) {
        return !unhealthy.getOrDefault(dependency, false);
    }

    public void clear() {
        consecutiveFailures.clear();
        unhealthy.clear();
    }
}

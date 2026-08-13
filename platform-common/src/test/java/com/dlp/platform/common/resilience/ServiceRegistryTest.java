package com.dlp.platform.common.resilience;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 服务注册与实例摘除测试（Req 18.4/18.5：连续 3 次失败摘除）。
 */
class ServiceRegistryTest {

    @Test
    void unhealthyInstanceRemovedAfterThreeFailures() {
        InMemoryHealthChecker checker = new InMemoryHealthChecker();
        ServiceRegistry registry = new ServiceRegistry();
        HealthCheckScheduler scheduler = new HealthCheckScheduler(checker, registry);

        // 探针始终失败
        scheduler.registerProbe("inst-1", () -> false);
        assertThat(registry.isRegistered("inst-1")).isTrue();

        scheduler.runHealthChecks();
        scheduler.runHealthChecks();
        assertThat(registry.isRegistered("inst-1")).isTrue(); // 2 次未达阈值
        scheduler.runHealthChecks(); // 第 3 次 → 不健康 → 摘除
        assertThat(registry.isRegistered("inst-1")).isFalse();
    }

    @Test
    void healthyInstanceRetained() {
        InMemoryHealthChecker checker = new InMemoryHealthChecker();
        ServiceRegistry registry = new ServiceRegistry();
        HealthCheckScheduler scheduler = new HealthCheckScheduler(checker, registry);
        scheduler.registerProbe("inst-2", () -> true);
        scheduler.runHealthChecks();
        scheduler.runHealthChecks();
        assertThat(registry.isRegistered("inst-2")).isTrue();
    }

    @Test
    void recoveredInstanceRejoinsAfterSuccess() {
        InMemoryHealthChecker checker = new InMemoryHealthChecker();
        ServiceRegistry registry = new ServiceRegistry();
        HealthCheckScheduler scheduler = new HealthCheckScheduler(checker, registry);
        var healthy = new java.util.concurrent.atomic.AtomicBoolean(false);
        scheduler.registerProbe("inst-3", healthy::get);
        // 失败 3 次 → 摘除
        scheduler.runHealthChecks();
        scheduler.runHealthChecks();
        scheduler.runHealthChecks();
        assertThat(registry.isRegistered("inst-3")).isFalse();
        // 恢复后重新注册并健康 → 重新加入（重新 registerProbe 或 register）
        healthy.set(true);
        registry.register("inst-3");
        scheduler.runHealthChecks(); // 健康探针 → 不摘除
        assertThat(registry.isRegistered("inst-3")).isTrue();
    }
}

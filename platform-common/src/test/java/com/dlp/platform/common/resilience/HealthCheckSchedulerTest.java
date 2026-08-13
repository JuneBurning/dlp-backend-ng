package com.dlp.platform.common.resilience;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link HealthCheckScheduler} 单元测试（Req 18.4/18.5）：探针注册/健康记录调用/
 * 探针抛异常降级为不健康/连续 3 次失败摘除/健康实例保留。
 * HealthChecker 为协作者接口用 Mockito 模拟；ServiceRegistry 为内存简单容器用真实实例。
 */
@ExtendWith(MockitoExtension.class)
class HealthCheckSchedulerTest {

    @Mock
    private HealthChecker healthChecker;

    private ServiceRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new ServiceRegistry();
    }

    @Test
    void registerProbeRegistersInRegistry() {
        HealthCheckScheduler scheduler = new HealthCheckScheduler(healthChecker, registry);
        scheduler.registerProbe("inst-1", () -> true);
        assertThat(registry.isRegistered("inst-1")).isTrue();
        assertThat(registry.registered()).containsExactly("inst-1");
    }

    @Test
    void runHealthChecksRecordsHealthyResult() {
        HealthCheckScheduler scheduler = new HealthCheckScheduler(healthChecker, registry);
        scheduler.registerProbe("inst-1", () -> true);
        // 健康探针 → record(inst-1, true)；isHealthy 返回 true → 不摘除
        when(healthChecker.isHealthy("inst-1")).thenReturn(true);

        scheduler.runHealthChecks();

        verify(healthChecker).record(eq("inst-1"), eq(true));
        assertThat(registry.isRegistered("inst-1")).isTrue();
    }

    @Test
    void runHealthChecksRecordsUnhealthyResult() {
        HealthCheckScheduler scheduler = new HealthCheckScheduler(healthChecker, registry);
        scheduler.registerProbe("inst-1", () -> false);
        // 探针失败 → record(inst-1, false)；尚未达 3 次 → isHealthy 仍 true → 不摘除
        when(healthChecker.isHealthy("inst-1")).thenReturn(true);

        scheduler.runHealthChecks();

        verify(healthChecker).record(eq("inst-1"), eq(false));
        assertThat(registry.isRegistered("inst-1")).isTrue();
    }

    @Test
    void probeThrowingExceptionDegradesToUnhealthy() {
        HealthCheckScheduler scheduler = new HealthCheckScheduler(healthChecker, registry);
        scheduler.registerProbe("inst-1", () -> { throw new RuntimeException("boom"); });
        // 异常 → healthy=false → record(inst-1, false)
        when(healthChecker.isHealthy("inst-1")).thenReturn(true);

        scheduler.runHealthChecks();

        verify(healthChecker).record(eq("inst-1"), eq(false));
    }

    @Test
    void unhealthyInstanceRemovedFromRegistry() {
        HealthCheckScheduler scheduler = new HealthCheckScheduler(healthChecker, registry);
        scheduler.registerProbe("inst-1", () -> false);
        // HealthChecker 判定不健康 → 从注册表摘除
        when(healthChecker.isHealthy("inst-1")).thenReturn(false);

        scheduler.runHealthChecks();

        assertThat(registry.isRegistered("inst-1")).isFalse();
    }

    @Test
    void healthyInstanceRetainedEvenAfterMultipleChecks() {
        HealthCheckScheduler scheduler = new HealthCheckScheduler(healthChecker, registry);
        AtomicInteger calls = new AtomicInteger();
        scheduler.registerProbe("inst-1", () -> {
            calls.incrementAndGet();
            return true;
        });
        when(healthChecker.isHealthy("inst-1")).thenReturn(true);

        scheduler.runHealthChecks();
        scheduler.runHealthChecks();
        scheduler.runHealthChecks();

        verify(healthChecker, times(3)).record(eq("inst-1"), eq(true));
        assertThat(calls.get()).isEqualTo(3);
        assertThat(registry.isRegistered("inst-1")).isTrue();
    }

    @Test
    void alreadyRemovedInstanceNotRemovedAgain() {
        HealthCheckScheduler scheduler = new HealthCheckScheduler(healthChecker, registry);
        scheduler.registerProbe("inst-1", () -> false);
        // 先摘除（手动模拟已被前两轮摘除）
        registry.remove("inst-1");
        when(healthChecker.isHealthy("inst-1")).thenReturn(false);

        // 再次运行 → registry.isRegistered=false → 不重复 remove（不抛异常）
        scheduler.runHealthChecks();
        verify(healthChecker).record(eq("inst-1"), eq(false));
        assertThat(registry.isRegistered("inst-1")).isFalse();
    }

    @Test
    void multipleProbesEachChecked() {
        HealthCheckScheduler scheduler = new HealthCheckScheduler(healthChecker, registry);
        scheduler.registerProbe("inst-1", () -> true);
        scheduler.registerProbe("inst-2", () -> false);
        when(healthChecker.isHealthy("inst-1")).thenReturn(true);
        when(healthChecker.isHealthy("inst-2")).thenReturn(false);

        scheduler.runHealthChecks();

        verify(healthChecker).record(eq("inst-1"), eq(true));
        verify(healthChecker).record(eq("inst-2"), eq(false));
        assertThat(registry.isRegistered("inst-1")).isTrue();
        assertThat(registry.isRegistered("inst-2")).isFalse();
    }

    @Test
    void noProbesNoInteraction() {
        HealthCheckScheduler scheduler = new HealthCheckScheduler(healthChecker, registry);
        scheduler.runHealthChecks();
        verify(healthChecker, never()).record(anyString(), anyBoolean());
        assertThat(registry.registered()).isEmpty();
    }
}

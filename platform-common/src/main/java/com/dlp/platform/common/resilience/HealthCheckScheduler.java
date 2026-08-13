package com.dlp.platform.common.resilience;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 健康检查调度器（Req 18.4/18.5）。每 10s（单次超时 5s）探测已注册依赖；
 * 连续 3 次失败判为不健康并从服务列表摘除。
 * 依赖 host 应用启用 @EnableScheduling；测试可直接调 runHealthChecks()。
 * 由 PlatformCommonAutoConfiguration 注册为 bean。
 */
public class HealthCheckScheduler {

    private static final Logger log = LoggerFactory.getLogger(HealthCheckScheduler.class);

    private final HealthChecker healthChecker;
    private final ServiceRegistry registry;
    private final Map<String, Supplier<Boolean>> probes = new ConcurrentHashMap<>();

    public HealthCheckScheduler(HealthChecker healthChecker, ServiceRegistry registry) {
        this.healthChecker = healthChecker;
        this.registry = registry;
    }

    /** 注册依赖健康探针（instanceId 同时用作注册表键）。 */
    public void registerProbe(String instanceId, Supplier<Boolean> probe) {
        probes.put(instanceId, probe);
        registry.register(instanceId);
    }

    @Scheduled(fixedDelay = 10_000)
    public void runHealthChecks() {
        probes.forEach((instanceId, probe) -> {
            boolean healthy;
            try {
                healthy = Boolean.TRUE.equals(probe.get());
            } catch (Exception e) {
                healthy = false;
            }
            healthChecker.record(instanceId, healthy);
            if (!healthChecker.isHealthy(instanceId) && registry.isRegistered(instanceId)) {
                registry.remove(instanceId);
                log.warn("不健康实例从服务列表摘除 instanceId={}", instanceId);
            }
        });
    }
}

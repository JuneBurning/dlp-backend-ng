package com.dlp.platform.common.resilience;

/**
 * 健康检查器（Req 18.4/18.5）。依赖连续 3 次健康检查失败判为不健康并触发熔断；
 * 不健康实例 10 秒内从服务列表摘除。
 */
public interface HealthChecker {

    /**
     * 记录一次检查结果。返回判定的健康状态。
     */
    boolean record(String dependency, boolean healthy);

    /** 当前是否健康。 */
    boolean isHealthy(String dependency);
}

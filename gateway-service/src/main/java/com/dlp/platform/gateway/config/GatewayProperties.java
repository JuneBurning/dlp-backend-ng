package com.dlp.platform.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

/**
 * 网关配置。生产级参数化：Redis 令牌桶限流 + 转发超时/连接池 + 下游寻址映射 + CORS。
 *
 * <p>字段说明：
 * <ul>
 *   <li>{@code rateLimitCapacity}/{@code rateLimitRefillPerSec}：Redis 令牌桶容量与每秒补充速率（按 tenantId 分桶）。</li>
 *   <li>{@code targets}：serviceName → baseURL 映射，缺省回退 {@code http://localhost:{port}}。
 *       k8s 下用 {@code application-k8s.yml} 映射到 Service DNS 名。</li>
 *   <li>{@code forwardConnect/ReadTimeoutMillis}：下游连接/读超时，避免下游慢调用拖垮网关线程。</li>
 *   <li>{@code forwardPoolMaxTotal/PerRoute}：Apache HttpClient5 连接池上限。</li>
 *   <li>{@code corsAllowedOrigins}：CORS 允许源；{@code *} 为 dev 默认，生产应按域名收紧。</li>
 * </ul>
 */
@ConfigurationProperties(prefix = "dlp.gateway")
public record GatewayProperties(
        int rateLimitCapacity,
        int rateLimitRefillPerSec,
        Map<String, String> targets,
        int forwardConnectTimeoutMillis,
        int forwardReadTimeoutMillis,
        int forwardPoolMaxTotal,
        int forwardPoolMaxPerRoute,
        String corsAllowedOrigins
) {

    /** 紧凑构造：为可空/可缺省字段赋默认值，保证生产配置缺失时不致 NPE 或零值。 */
    public GatewayProperties {
        targets = targets == null ? Map.of() : Map.copyOf(targets);
        if (forwardConnectTimeoutMillis <= 0) {
            forwardConnectTimeoutMillis = 2000;
        }
        if (forwardReadTimeoutMillis <= 0) {
            forwardReadTimeoutMillis = 10000;
        }
        if (forwardPoolMaxTotal <= 0) {
            forwardPoolMaxTotal = 200;
        }
        if (forwardPoolMaxPerRoute <= 0) {
            forwardPoolMaxPerRoute = 50;
        }
        if (corsAllowedOrigins == null || corsAllowedOrigins.isBlank()) {
            corsAllowedOrigins = "*";
        }
    }

    /** 解析下游目标 baseURL：优先 targets 映射，缺省回退 localhost:{port}。 */
    public String resolveTarget(String serviceName, int port) {
        String base = targets.get(serviceName);
        if (base != null && !base.isBlank()) {
            return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        }
        return "http://localhost:" + port;
    }
}

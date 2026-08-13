package com.dlp.platform.common.storage;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版地理富化存储（默认兜底）。
 * <p>无外部 GeoIP 库时使用；测试可 {@link #seed} 注入样例。
 * lookup 按 {@code tenantId + ip} 联合过滤（Req 13 多租户隔离）。
 * 由 {@code PlatformCommonAutoConfiguration} 以 {@code @Bean @ConditionalOnMissingBean} 注册，
 * 真实 HTTP 实现可覆盖。
 */
public class InMemoryGeoStore implements GeoStore {

    /** key = tenantId + "|" + ip。 */
    private final Map<String, GeoInfo> byTenantIp = new ConcurrentHashMap<>();

    /** 注入一条样例 IP→地理映射（按租户隔离）。 */
    public void seed(String tenantId, String ip, GeoInfo info) {
        if (tenantId != null && !tenantId.isBlank() && ip != null && !ip.isBlank()) {
            byTenantIp.put(tenantId + "|" + ip, info);
        }
    }

    /** 测试便利：清空。 */
    public void clear() {
        byTenantIp.clear();
    }

    /** 测试便利：当前键集合。 */
    public java.util.Set<String> allKeys() {
        return java.util.Set.copyOf(byTenantIp.keySet());
    }

    @Override
    public Optional<GeoInfo> lookup(String tenantId, String ip) {
        if (tenantId == null || tenantId.isBlank() || ip == null || ip.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(byTenantIp.get(tenantId + "|" + ip));
    }
}

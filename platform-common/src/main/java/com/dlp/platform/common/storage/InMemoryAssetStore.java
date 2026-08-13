package com.dlp.platform.common.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存版资产富化存储（默认兜底）。
 * <p>无外部资产库时使用；测试可 {@link #seed} 注入样例资产。
 * lookup 先按 {@code tenantId} 过滤（Req 13 多租户隔离），再按 host/ip/user 任一匹配。
 * 由 {@code PlatformCommonAutoConfiguration} 以 {@code @Bean @ConditionalOnMissingBean} 注册，
 * 真实 OpenSearch 实现可覆盖。
 */
public class InMemoryAssetStore implements AssetStore {

    private final List<Seed> seeds = new CopyOnWriteArrayList<>();

    /** 资产种子（含租户 + 匹配键）。 */
    public record Seed(AssetInfo info, String tenantId, String host, String ip, String user) {
    }

    /** 注入一条样例资产（按租户 + host/ip/user 任一匹配命中）。 */
    public void seed(AssetInfo info, String tenantId, String host, String ip, String user) {
        seeds.add(new Seed(info, tenantId, host, ip, user));
    }

    /** 测试便利：清空。 */
    public void clear() {
        seeds.clear();
    }

    @Override
    public Optional<AssetInfo> lookup(String tenantId, String host, String ip, String user) {
        if (tenantId == null || tenantId.isBlank()) {
            return Optional.empty();
        }
        for (Seed s : seeds) {
            if (!tenantId.equals(s.tenantId())) {
                continue;
            }
            if (matches(s, host, ip, user)) {
                return Optional.of(s.info());
            }
        }
        return Optional.empty();
    }

    private boolean matches(Seed s, String host, String ip, String user) {
        if (s.host() != null && !s.host().isBlank() && s.host().equalsIgnoreCase(host)) {
            return true;
        }
        if (s.ip() != null && !s.ip().isBlank() && s.ip().equals(ip)) {
            return true;
        }
        return s.user() != null && !s.user().isBlank() && s.user().equalsIgnoreCase(user);
    }

    public List<Seed> all() {
        return List.copyOf(seeds);
    }
}

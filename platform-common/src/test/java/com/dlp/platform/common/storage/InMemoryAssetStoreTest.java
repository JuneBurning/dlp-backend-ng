package com.dlp.platform.common.storage;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InMemoryAssetStore} 单元测试：seed/lookup/匹配/租户隔离/边界。
 */
class InMemoryAssetStoreTest {

    private static final AssetStore.AssetInfo INFO =
            new AssetStore.AssetInfo("ast-1", "win-srv-01", "alice", "infra", "high", "Linux", "DC1");

    @Test
    void lookupByHostMatches() {
        InMemoryAssetStore s = new InMemoryAssetStore();
        s.seed(INFO, "t1", "win-srv-01", "10.0.0.1", "admin");
        assertThat(s.lookup("t1", "win-srv-01", null, null)).contains(INFO);
    }

    @Test
    void lookupByIpMatches() {
        InMemoryAssetStore s = new InMemoryAssetStore();
        s.seed(INFO, "t1", "win-srv-01", "10.0.0.1", "admin");
        assertThat(s.lookup("t1", null, "10.0.0.1", null)).contains(INFO);
    }

    @Test
    void lookupByUserMatchesCaseInsensitively() {
        InMemoryAssetStore s = new InMemoryAssetStore();
        s.seed(INFO, "t1", "win-srv-01", "10.0.0.1", "admin");
        assertThat(s.lookup("t1", null, null, "ADMIN")).contains(INFO);
    }

    @Test
    void lookupIsTenantIsolated() {
        InMemoryAssetStore s = new InMemoryAssetStore();
        s.seed(INFO, "t1", "win-srv-01", "10.0.0.1", "admin");
        // 不同租户即便 host 相同也不应命中（Req 13）
        assertThat(s.lookup("t2", "win-srv-01", "10.0.0.1", "admin")).isEmpty();
    }

    @Test
    void blankTenantIdReturnsEmpty() {
        InMemoryAssetStore s = new InMemoryAssetStore();
        s.seed(INFO, "t1", "win-srv-01", "10.0.0.1", "admin");
        assertThat(s.lookup(null, "win-srv-01", null, null)).isEmpty();
        assertThat(s.lookup(" ", "win-srv-01", null, null)).isEmpty();
        assertThat(s.lookup("", "win-srv-01", null, null)).isEmpty();
    }

    @Test
    void noSeedReturnsEmpty() {
        assertThat(new InMemoryAssetStore().lookup("t1", "h", "ip", "u")).isEmpty();
    }

    @Test
    void multipleSeedsReturnsFirstMatch() {
        InMemoryAssetStore s = new InMemoryAssetStore();
        s.seed(INFO, "t1", "h1", null, null);
        s.seed(new AssetStore.AssetInfo("ast-2", "h2", "bob", "ops", "low", "Win", "DC2"),
                "t1", "h2", null, null);
        Optional<AssetStore.AssetInfo> got = s.lookup("t1", "h2", null, null);
        assertThat(got).isPresent();
        assertThat(got.get().assetId()).isEqualTo("ast-2");
    }

    @Test
    void clearRemovesSeeds() {
        InMemoryAssetStore s = new InMemoryAssetStore();
        s.seed(INFO, "t1", "win-srv-01", "10.0.0.1", "admin");
        s.clear();
        assertThat(s.lookup("t1", "win-srv-01", "10.0.0.1", "admin")).isEmpty();
        assertThat(s.all()).isEmpty();
    }
}

package com.dlp.platform.common.storage;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InMemoryGeoStore} 单元测试：seed/lookup/租户隔离/边界。
 */
class InMemoryGeoStoreTest {

    private static final GeoStore.GeoInfo GEO =
            new GeoStore.GeoInfo("China", "CN", "Hangzhou", "AS123");

    @Test
    void lookupByTenantAndIpMatches() {
        InMemoryGeoStore g = new InMemoryGeoStore();
        g.seed("t1", "10.0.0.1", GEO);
        assertThat(g.lookup("t1", "10.0.0.1")).contains(GEO);
    }

    @Test
    void lookupIsTenantIsolated() {
        InMemoryGeoStore g = new InMemoryGeoStore();
        g.seed("t1", "10.0.0.1", GEO);
        // 同 IP 不同租户不应命中（Req 13）
        assertThat(g.lookup("t2", "10.0.0.1")).isEmpty();
    }

    @Test
    void blankTenantOrIpReturnsEmpty() {
        InMemoryGeoStore g = new InMemoryGeoStore();
        g.seed("t1", "10.0.0.1", GEO);
        assertThat(g.lookup(null, "10.0.0.1")).isEmpty();
        assertThat(g.lookup(" ", "10.0.0.1")).isEmpty();
        assertThat(g.lookup("t1", null)).isEmpty();
        assertThat(g.lookup("t1", "")).isEmpty();
    }

    @Test
    void noSeedReturnsEmpty() {
        assertThat(new InMemoryGeoStore().lookup("t1", "10.0.0.1")).isEmpty();
    }

    @Test
    void seedIgnoresBlankKeys() {
        InMemoryGeoStore g = new InMemoryGeoStore();
        g.seed("", "10.0.0.1", GEO);
        g.seed("t1", "", GEO);
        assertThat(g.allKeys()).isEmpty();
    }

    @Test
    void clearRemovesSeeds() {
        InMemoryGeoStore g = new InMemoryGeoStore();
        g.seed("t1", "10.0.0.1", GEO);
        g.clear();
        assertThat(g.lookup("t1", "10.0.0.1")).isEmpty();
    }

    @Test
    void multipleTenantsSameIp() {
        InMemoryGeoStore g = new InMemoryGeoStore();
        g.seed("t1", "10.0.0.1", GEO);
        g.seed("t2", "10.0.0.1", new GeoStore.GeoInfo("US", "US", "NYC", "AS999"));
        assertThat(g.lookup("t1", "10.0.0.1").orElseThrow().country()).isEqualTo("China");
        assertThat(g.lookup("t2", "10.0.0.1").orElseThrow().country()).isEqualTo("US");
    }
}

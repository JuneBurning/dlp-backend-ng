package com.dlp.platform.etl.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * H2 内嵌（PG 模式）下验证 {@link JpaSourceConfigStore} 持久化与按 (tenantId,sourceType) 幂等 upsert
 * （仿 {@code JpaRetentionConfigStoreH2Test}）。connectionParams 经 {@link ConnectionParamsConverter} 往返。
 */
@DataJpaTest
@Import(JpaSourceConfigStore.class)
@TestPropertySource(properties = "dlp.etl.config-store=jpa")
class JpaSourceConfigStoreH2Test {

    @Autowired
    private SourceConfigStore store;

    @Test
    void registerPersistsAndAllReturns() {
        store.register(new SourceConfigStore.SourceConfig("t1", "FILE", true, 30000L, Map.of("path", "/var/log/a.log")));
        store.register(new SourceConfigStore.SourceConfig("t2", "SYSLOG", true, null, Map.of()));

        assertThat(store.all()).hasSize(2);
        assertThat(store.all()).extracting(SourceConfigStore.SourceConfig::tenantId).contains("t1", "t2");
    }

    @Test
    void registerIsUpsertByKey() {
        store.register(new SourceConfigStore.SourceConfig("t1", "FILE", true, 30000L, Map.of()));
        store.register(new SourceConfigStore.SourceConfig("t1", "FILE", false, 60000L, Map.of("path", "/x")));

        assertThat(store.all()).hasSize(1);
        SourceConfigStore.SourceConfig got = store.all().get(0);
        assertThat(got.enabled()).isFalse();
        assertThat(got.pollIntervalMs()).isEqualTo(60000L);
        assertThat(got.connectionParams()).containsEntry("path", "/x");
    }

    @Test
    void forTenantFilters() {
        store.register(new SourceConfigStore.SourceConfig("t1", "FILE", true, null, Map.of()));
        store.register(new SourceConfigStore.SourceConfig("t1", "SYSLOG", true, null, Map.of()));
        store.register(new SourceConfigStore.SourceConfig("t2", "FILE", true, null, Map.of()));

        assertThat(store.forTenant("t1")).hasSize(2);
        assertThat(store.forTenant("t2")).hasSize(1);
        assertThat(store.forTenant("t3")).isEmpty();
    }
}

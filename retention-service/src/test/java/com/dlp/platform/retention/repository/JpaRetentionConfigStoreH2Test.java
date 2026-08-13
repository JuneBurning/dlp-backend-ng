package com.dlp.platform.retention.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * H2 内嵌（PG 模式）下验证 {@link JpaRetentionConfigStore} 持久化与按 tenantId 幂等 upsert
 * （常规套件，无需 Docker）。真实 PostgreSQL 同表结构，方言兼容。
 */
@DataJpaTest
@Import(JpaRetentionConfigStore.class)
@TestPropertySource(properties = "dlp.retention.config-store=jpa")
class JpaRetentionConfigStoreH2Test {

    @Autowired
    private RetentionConfigStore store;

    @Test
    void registerPersistsAndAllReturns() {
        store.register(new RetentionConfigStore.RetentionConfig("t1", 90, 7, 30));
        store.register(new RetentionConfigStore.RetentionConfig("t2", 365, 30, 90));

        assertThat(store.all()).hasSize(2);
        assertThat(store.all()).extracting(RetentionConfigStore.RetentionConfig::tenantId)
                .contains("t1", "t2");
    }

    @Test
    void registerIsUpsertByTenantId() {
        store.register(new RetentionConfigStore.RetentionConfig("t1", 90, 7, 30));
        store.register(new RetentionConfigStore.RetentionConfig("t1", 365, 14, 60));

        assertThat(store.all()).hasSize(1);
        RetentionConfigStore.RetentionConfig got = store.all().get(0);
        assertThat(got.tenantId()).isEqualTo("t1");
        assertThat(got.retentionDays()).isEqualTo(365);
        assertThat(got.hotDays()).isEqualTo(14);
        assertThat(got.warmDays()).isEqualTo(60);
    }

    @Test
    void allEmptyWhenNoneRegistered() {
        assertThat(store.all()).isEmpty();
    }
}

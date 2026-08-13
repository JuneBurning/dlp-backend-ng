package com.dlp.platform.etl.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * H2 内嵌（PG 模式）下验证 {@link JpaEtlRunStore} 持久化与租户查询（仿 {@code JpaRetentionConfigStoreH2Test}）。
 */
@DataJpaTest
@Import(JpaEtlRunStore.class)
@TestPropertySource(properties = "dlp.etl.run-store=jpa")
class JpaEtlRunStoreH2Test {

    @Autowired
    private EtlRunStore store;

    @Test
    void savePersistsAndForTenantPaginates() {
        store.save(EtlRunStore.EtlRun.done("r1", "t1", "HTTP", 1L, "OK", 1, 0, null));
        store.save(EtlRunStore.EtlRun.done("r2", "t1", "SIEM", 2L, "DIRTY", 0, 1, "bad"));
        store.save(EtlRunStore.EtlRun.done("r3", "t2", "HTTP", 3L, "OK", 1, 0, null));

        Object t1Page = store.forTenant("t1", 1, 10).get("items");
        assertThat(t1Page).isInstanceOf(java.util.List.class);
        assertThat((java.util.List<?>) t1Page).hasSize(2);
        assertThat(store.stats().get("total")).isEqualTo(3L);
    }

    @Test
    void forTenantEmptyWhenNone() {
        Object items = store.forTenant("t-none", 1, 10).get("items");
        assertThat((java.util.List<?>) items).isEmpty();
    }
}

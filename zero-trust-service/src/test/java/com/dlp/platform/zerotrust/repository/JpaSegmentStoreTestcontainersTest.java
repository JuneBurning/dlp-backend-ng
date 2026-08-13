package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Segment;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 真实 PostgreSQL 下验证 {@link JpaSegmentStore} 网段持久化与租户隔离。
 * 无 Docker 时 {@code disabledWithoutDocker=true} 优雅跳过；缺省（无 ZT_E2E_PG 环境变量）也跳过，
 * 避免拉取 postgres 镜像拖慢常规套件。显式验证：{@code ZT_E2E_PG=true ./mvnw ... -Dtest=JpaSegmentStoreTestcontainersTest}。
 * JPA 逻辑另有 H2 版 {@link JpaSegmentStoreH2Test} 常规覆盖。
 */
@Testcontainers(disabledWithoutDocker = true)
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "ZT_E2E_PG", matches = "true")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaSegmentStore.class)
@TestPropertySource(properties = "dlp.zerotrust.segment.provider=jpa")
class JpaSegmentStoreTestcontainersTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void postgresProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired
    private SegmentStore segmentStore;

    @Test
    void putAndFindByTenant_isolatedByTenant() {
        segmentStore.put(new Segment("seg-1", "t1", "prod", "10.0.0.0/24"));
        segmentStore.put(new Segment("seg-2", "t1", "office", "10.0.1.0/24"));
        segmentStore.put(new Segment("seg-3", "t2", "other", "10.0.2.0/24"));

        assertThat(segmentStore.findByTenant("t1")).hasSize(2);
        assertThat(segmentStore.findByTenant("t2")).hasSize(1);
        assertThat(segmentStore.findByTenant("t3")).isEmpty();
    }

    @Test
    void put_isIdempotentUpdate() {
        segmentStore.put(new Segment("seg-x", "t1", "old", "10.0.0.0/24"));
        segmentStore.put(new Segment("seg-x", "t1", "new", "10.0.1.0/24"));
        assertThat(segmentStore.findByTenant("t1")).hasSize(1)
                .first().extracting(Segment::name).isEqualTo("new");
    }
}

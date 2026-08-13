package com.dlp.platform.policy.repository;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.enums.PolicyStatus;
import com.dlp.platform.common.model.Policy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testcontainers 集成测试（Task 24.3）：真实 PostgreSQL 下验证 JpaPolicyStore 持久化与租户隔离。
 * 无 Docker 时 {@code disabledWithoutDocker=true} 优雅跳过；缺省（无 POLICY_E2E_PG 环境变量）也跳过，
 * 避免拉取 postgres:16-alpine 镜像拖慢/卡住常规套件（本机未缓存）。
 * 显式验证：{@code POLICY_E2E_PG=true ./mvnw ... -Dtest=TestcontainersJpaPolicyStoreTest}。
 */
@Testcontainers(disabledWithoutDocker = true)
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "POLICY_E2E_PG", matches = "true")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaPolicyStore.class)
class TestcontainersJpaPolicyStoreTest {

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
    private JpaPolicyStore store;

    @Test
    void saveAndFindOnRealPostgres_isolatedByTenant() {
        store.save(new Policy("p1", "t1", Channel.EMAIL, "{\"keywords\":[\"x\"]}", 1, PolicyStatus.DRAFT));
        assertThat(store.findById("t1", "p1")).isPresent();
        // 跨租户隔离（Req 13.1）
        assertThat(store.findById("t2", "p1")).isEmpty();
    }
}

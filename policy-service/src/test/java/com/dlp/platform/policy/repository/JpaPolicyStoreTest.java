package com.dlp.platform.policy.repository;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.enums.PolicyStatus;
import com.dlp.platform.common.model.Policy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JPA 策略存储切片测试：验证 H2 持久化、租户隔离谓词与版本/状态存取。
 */
@DataJpaTest
@Import(JpaPolicyStore.class)
class JpaPolicyStoreTest {

    @Autowired
    private JpaPolicyStore store;

    @Test
    void saveAndFindById() {
        Policy policy = new Policy("p1", "t1", Channel.EMAIL, "{\"keywords\":[\"x\"]}", 1, PolicyStatus.DRAFT);
        store.save(policy);

        Optional<Policy> found = store.findById("t1", "p1");
        assertThat(found).isPresent();
        assertThat(found.get().version()).isEqualTo(1);
        assertThat(found.get().status()).isEqualTo(PolicyStatus.DRAFT);
        assertThat(found.get().channel()).isEqualTo(Channel.EMAIL);
    }

    @Test
    void findById_isolatedByTenant() {
        store.save(new Policy("p2", "t1", Channel.FILE, "{}", 1, PolicyStatus.DRAFT));
        // 另一租户查询同一 policyId → 命中不到（隔离谓词）
        assertThat(store.findById("t2", "p2")).isEmpty();
    }

    @Test
    void findByTenant_onlyReturnsOwnPolicies() {
        store.save(new Policy("p3", "t1", Channel.FILE, "{}", 1, PolicyStatus.DRAFT));
        store.save(new Policy("p4", "t2", Channel.FILE, "{}", 1, PolicyStatus.DRAFT));
        assertThat(store.findByTenant("t1")).hasSize(1).extracting(Policy::policyId).contains("p3");
    }

    @Test
    void save_upsertKeepsIdBumpsVersion() {
        store.save(new Policy("p5", "t1", Channel.EMAIL, "{}", 1, PolicyStatus.DRAFT));
        store.save(new Policy("p5", "t1", Channel.EMAIL, "{}", 2, PolicyStatus.PUBLISHED));
        Policy found = store.findById("t1", "p5").orElseThrow();
        assertThat(found.version()).isEqualTo(2);
        assertThat(found.status()).isEqualTo(PolicyStatus.PUBLISHED);
    }
}

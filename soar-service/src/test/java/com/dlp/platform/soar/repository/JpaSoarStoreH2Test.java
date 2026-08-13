package com.dlp.platform.soar.repository;

import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Integration;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * H2 内嵌下验证 {@link JpaSoarStore} 四类域（playbook/action/integration/job）持久化与租户隔离、
 * 以及 JSON 列（steps/required_params/config）往返（常规套件，无需 Docker）。
 * 真实 PostgreSQL 见 {@code TestcontainersSoarStoreTest}（SOAR_E2E_PG=true 时跑）。
 */
@DataJpaTest
@Import({JpaSoarStore.class, ObjectMapper.class})
@TestPropertySource(properties = {
        "dlp.soar.store.provider=jpa",
        "dlp.soar.idempotency.provider=inmem"
})
class JpaSoarStoreH2Test {

    @Autowired
    private SoarStore store;

    @Test
    void playbookPersistsWithStepsAndIsolatesByTenant() {
        Playbook pb = new Playbook("pb-1", "t1", "leak-response", List.of(
                new Playbook.PlaybookStep("act-1", Map.of("k", "v")),
                new Playbook.PlaybookStep("act-2", Map.of())));
        store.putPlaybook(pb);
        Optional<Playbook> got = store.findPlaybook("t1", "pb-1");
        assertThat(got).isPresent();
        assertThat(got.get().steps()).hasSize(2);
        assertThat(got.get().steps().get(0).actionId()).isEqualTo("act-1");
        assertThat(got.get().steps().get(0).params()).containsEntry("k", "v");
        assertThat(store.findPlaybook("t2", "pb-1")).isEmpty();
    }

    @Test
    void actionPersistsWithRequiredParams() {
        Action a = new Action("act-1", "t1", "block-user", List.of("userId", "reason"), 2, false);
        store.putAction(a);
        Action got = store.findAction("t1", "act-1").orElseThrow();
        assertThat(got.name()).isEqualTo("block-user");
        assertThat(got.requiredParams()).containsExactly("userId", "reason");
        assertThat(got.failFirstN()).isEqualTo(2);
    }

    @Test
    void integrationPersistsWithConfig() {
        Integration i = new Integration("int-1", "t1", "slack", Map.of("url", "https://x", "timeout", 5));
        store.putIntegration(i);
        Integration got = store.findIntegration("t1", "int-1").orElseThrow();
        assertThat(got.config()).containsEntry("url", "https://x").containsEntry("timeout", 5);
    }

    @Test
    void jobPersistsAndQueriesByTenant() {
        PlaybookRun run = new PlaybookRun("job-1", "t1", "pb-1", "inc-1",
                JobStatus.COMPLETED, 2, 2, null, Instant.now(), Instant.now());
        store.putJob(run);
        assertThat(store.findJob("t1", "job-1")).isPresent();
        assertThat(store.findJob("t2", "job-1")).isEmpty();
        assertThat(store.jobsByTenant("t1")).hasSize(1);
    }

    @Test
    void putJobIsIdempotentUpdate() {
        PlaybookRun r1 = new PlaybookRun("job-2", "t1", "pb", "inc", JobStatus.RUNNING, 3, 1, null, Instant.now(), null);
        store.putJob(r1);
        PlaybookRun r2 = new PlaybookRun("job-2", "t1", "pb", "inc", JobStatus.COMPLETED, 3, 3, null, Instant.now(), Instant.now());
        store.putJob(r2);
        assertThat(store.jobsByTenant("t1")).hasSize(1);
        assertThat(store.findJob("t1", "job-2").orElseThrow().status()).isEqualTo(JobStatus.COMPLETED);
    }
}

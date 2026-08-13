package com.dlp.platform.soar.repository;

import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Integration;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 内存 SOAR 存储单元测试。覆盖 playbooks/actions/integrations/jobs 的 put/find、
 * 按 tenantId+id 复合 key 隔离、jobsByTenant 租户过滤、clear。
 */
class InMemorySoarStoreTest {

    private InMemorySoarStore store;

    @BeforeEach
    void setup() {
        store = new InMemorySoarStore();
    }

    @Test
    void playbook_putAndFind() {
        Playbook pb = new Playbook("pb1", "t1", "响应剧本", List.of());
        store.putPlaybook(pb);
        assertThat(store.findPlaybook("t1", "pb1")).contains(pb);
    }

    @Test
    void playbook_findWrongIdOrTenant_empty() {
        store.putPlaybook(new Playbook("pb1", "t1", "n", List.of()));
        assertThat(store.findPlaybook("t1", "pb2")).isEmpty();
        assertThat(store.findPlaybook("t2", "pb1")).isEmpty();
    }

    @Test
    void action_putAndFind() {
        Action a = new Action("a1", "t1", "隔离主机", List.of("host"), 0, false);
        store.putAction(a);
        assertThat(store.findAction("t1", "a1")).contains(a);
        assertThat(store.findAction("t2", "a1")).isEmpty();
    }

    @Test
    void integration_putAndFind() {
        Integration i = new Integration("int1", "t1", "EDR", Map.of("url", "http://x"));
        store.putIntegration(i);
        assertThat(store.findIntegration("t1", "int1")).contains(i);
        assertThat(store.findIntegration("t1", "int2")).isEmpty();
    }

    @Test
    void job_putAndFind() {
        PlaybookRun run = run("job1", "t1", "pb1", JobStatus.RUNNING);
        store.putJob(run);
        assertThat(store.findJob("t1", "job1")).contains(run);
        assertThat(store.findJob("t2", "job1")).isEmpty();
    }

    @Test
    void jobsByTenant_filtersByTenant() {
        store.putJob(run("job1", "t1", "pb1", JobStatus.RUNNING));
        store.putJob(run("job2", "t1", "pb1", JobStatus.COMPLETED));
        store.putJob(run("job3", "t2", "pb2", JobStatus.RUNNING));
        assertThat(store.jobsByTenant("t1")).hasSize(2)
                .extracting(PlaybookRun::jobId).containsExactlyInAnyOrder("job1", "job2");
        assertThat(store.jobsByTenant("t2")).hasSize(1);
        assertThat(store.jobsByTenant("t-empty")).isEmpty();
    }

    @Test
    void put_overwritesExisting() {
        store.putPlaybook(new Playbook("pb1", "t1", "旧名", List.of()));
        store.putPlaybook(new Playbook("pb1", "t1", "新名", List.of()));
        Optional<Playbook> got = store.findPlaybook("t1", "pb1");
        assertThat(got).isPresent();
        assertThat(got.get().name()).isEqualTo("新名");
    }

    @Test
    void clear_removesAll() {
        store.putPlaybook(new Playbook("pb1", "t1", "n", List.of()));
        store.putAction(new Action("a1", "t1", "n", List.of(), 0, false));
        store.putIntegration(new Integration("i1", "t1", "n", Map.of()));
        store.putJob(run("job1", "t1", "pb1", JobStatus.PENDING));
        store.clear();
        assertThat(store.findPlaybook("t1", "pb1")).isEmpty();
        assertThat(store.findAction("t1", "a1")).isEmpty();
        assertThat(store.findIntegration("t1", "i1")).isEmpty();
        assertThat(store.findJob("t1", "job1")).isEmpty();
    }

    private PlaybookRun run(String jobId, String tenantId, String playbookId, JobStatus status) {
        return new PlaybookRun(jobId, tenantId, playbookId, "inc-" + jobId, status, 3, 0, null, Instant.now(), null);
    }
}

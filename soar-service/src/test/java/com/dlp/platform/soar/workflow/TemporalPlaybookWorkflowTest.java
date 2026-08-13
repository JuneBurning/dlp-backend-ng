package com.dlp.platform.soar.workflow;

import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.soar.config.SoarProperties;
import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;
import com.dlp.platform.soar.repository.InMemorySoarStore;
import com.dlp.platform.soar.repository.SoarStore;
import com.dlp.platform.soar.service.ActionExecutor;
import com.dlp.platform.soar.service.InMemoryActionExecutor;
import com.dlp.platform.soar.service.TemporalWorkflowEngine;
import com.dlp.platform.soar.service.WorkflowEngine;
import io.temporal.client.WorkflowClient;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link PlaybookWorkflowImpl} + {@link TemporalWorkflowEngine} 端到端验证（design.md §4.12/§8：SOAR=Temporal）。
 * 用 {@link TestWorkflowEnvironment}（进程内，无需 Temporal server/Docker），常规套件可跑。
 * 镜像 SoarServiceTest 的可靠性场景，证明 Temporal 移植保持相同最终状态语义
 * （Property 6：编排可靠性 ∈ {completed, failed, compensated}）。
 */
class TemporalPlaybookWorkflowTest {

    private static final String TASK_QUEUE = "soar-test";
    private static final String TENANT = "t1";

    private TestWorkflowEnvironment env;
    private InMemoryActionExecutor executor;
    private SoarStore store;
    private WorkflowEngine engine;
    private final SoarProperties props = new SoarProperties(3, 1, 10);

    @BeforeEach
    void setup() {
        env = TestWorkflowEnvironment.newInstance();
        Worker worker = env.newWorker(TASK_QUEUE);
        worker.registerWorkflowImplementationTypes(PlaybookWorkflowImpl.class);
        executor = new InMemoryActionExecutor();
        worker.registerActivitiesImplementations(new PlaybookActivitiesImpl(executor));
        env.start();

        store = new InMemorySoarStore();
        WorkflowClient client = env.getWorkflowClient();
        engine = new TemporalWorkflowEngine(client, store, props, TASK_QUEUE);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private Action action(String id, int failFirstN, boolean permanentFail) {
        Action a = new Action(id, TENANT, id, List.of(), failFirstN, permanentFail);
        store.putAction(a);
        return a;
    }

    private Playbook playbook(String id, String... actionIds) {
        List<Playbook.PlaybookStep> steps = java.util.stream.IntStream.range(0, actionIds.length)
                .mapToObj(i -> new Playbook.PlaybookStep(actionIds[i], Map.of()))
                .toList();
        Playbook p = new Playbook(id, TENANT, id, steps);
        store.putPlaybook(p);
        return p;
    }

    private PlaybookRun runFor(Playbook pb) {
        return new PlaybookRun("job-" + pb.playbookId(), TENANT, pb.playbookId(), "inc-" + pb.playbookId(),
                JobStatus.RUNNING, pb.steps().size(), 0, null, Instant.now(), null);
    }

    @Test
    void allStepsSucceed_completes() {
        action("act1", 0, false);
        action("act2", 0, false);
        Playbook pb = playbook("pb1", "act1", "act2");
        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);
        assertThat(finished.status()).isEqualTo(JobStatus.COMPLETED);
        assertThat(finished.completedSteps()).isEqualTo(2);
    }

    @Test
    void stepFailsAfterRetries_compensated() {
        action("act1", 0, false);                 // 成功
        action("act2", 99, false);                // 永远失败前 99 次 → 3 次重试耗尽
        Playbook pb = playbook("pb2", "act1", "act2");
        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);
        assertThat(finished.status()).isEqualTo(JobStatus.COMPENSATED);
        assertThat(finished.completedSteps()).isEqualTo(1); // act1 完成
    }

    @Test
    void firstStepFails_failed() {
        action("act1", 0, true);                  // 永久失败 → 无可补偿
        Playbook pb = playbook("pb3", "act1");
        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);
        assertThat(finished.status()).isEqualTo(JobStatus.FAILED);
        assertThat(finished.completedSteps()).isZero();
    }

    @Test
    void compensationFails_failed() {
        action("act1", 0, false);                 // 正向成功但其补偿失败
        executor.markCompensationFailing("act1");
        action("act2", 99, false);                // 正向失败 → 补偿 act1 失败 → FAILED
        Playbook pb = playbook("pb4", "act1", "act2");
        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);
        assertThat(finished.status()).isEqualTo(JobStatus.FAILED);
        assertThat(finished.completedSteps()).isEqualTo(1);
    }

    @Test
    void finishedRunPersistedToStore() {
        action("act1", 0, false);
        Playbook pb = playbook("pb5", "act1");
        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);
        // 适配器在同步执行后将最终态写回 SoarStore
        PlaybookRun persisted = store.findJob(TENANT, finished.jobId()).orElseThrow();
        assertThat(persisted.status()).isEqualTo(JobStatus.COMPLETED);
    }
}

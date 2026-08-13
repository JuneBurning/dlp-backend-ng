package com.dlp.platform.soar.service;

import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.soar.config.SoarProperties;
import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;
import com.dlp.platform.soar.repository.InMemorySoarStore;
import com.dlp.platform.soar.repository.SoarStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link InMemoryWorkflowEngine} 单元测试：直接驱动引擎（不经 SoarService），
 * 覆盖逐步骤执行、指数退避重试、首步失败/中步失败/补偿失败的最终状态语义
 * （Req 8.8/8.9/8.10）以及 backoff 计算。复用纯逻辑实现
 * {@link InMemorySoarStore} + {@link InMemoryActionExecutor} 作为受控协作件。
 */
class InMemoryWorkflowEngineTest {

    private static final String TENANT = "t1";

    private SoarStore store;
    private InMemoryActionExecutor executor;
    private InMemoryWorkflowEngine engine;

    @BeforeEach
    void setup() {
        store = new InMemorySoarStore();
        executor = new InMemoryActionExecutor();
        // initialMs=0 让 sleep 立即返回，maxMs=10；maxAttempts=3。
        engine = new InMemoryWorkflowEngine(store, executor, new SoarProperties(3, 0, 10));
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
    void allStepsSucceed_completesAndPersists() {
        action("act1", 0, false);
        action("act2", 0, false);
        Playbook pb = playbook("pb1", "act1", "act2");
        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);

        assertThat(finished.status()).isEqualTo(JobStatus.COMPLETED);
        assertThat(finished.completedSteps()).isEqualTo(2);
        assertThat(finished.lastError()).isNull();
        assertThat(store.findJob(TENANT, finished.jobId())).hasValue(finished);
    }

    @Test
    void retryThenSucceed_withinMaxAttempts_completes() {
        // failFirstN=2 → 第 1、2 次失败，第 3 次成功；maxAttempts=3 → 重试耗尽前成功
        action("act1", 2, false);
        Playbook pb = playbook("pb1", "act1");
        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);

        assertThat(finished.status()).isEqualTo(JobStatus.COMPLETED);
        assertThat(finished.completedSteps()).isEqualTo(1);
    }

    @Test
    void firstStepFails_failedNoCompensation() {
        // 永久失败 → 重试 3 次耗尽 → 无可补偿 → FAILED
        action("act1", 0, true);
        Playbook pb = playbook("pb1", "act1");
        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);

        assertThat(finished.status()).isEqualTo(JobStatus.FAILED);
        assertThat(finished.completedSteps()).isZero();
        assertThat(finished.lastError()).contains("act1");
    }

    @Test
    void middleStepFails_compensated() {
        // act1 成功，act2 永久失败 → 补偿 act1（成功）→ COMPENSATED
        action("act1", 0, false);
        action("act2", 0, true);
        Playbook pb = playbook("pb1", "act1", "act2");
        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);

        assertThat(finished.status()).isEqualTo(JobStatus.COMPENSATED);
        assertThat(finished.completedSteps()).isEqualTo(1); // act1 完成
    }

    @Test
    void compensationFails_failed() {
        // act1 正向成功但其补偿失败；act2 失败 → 补偿 act1 失败 → FAILED
        action("act1", 0, false);
        executor.markCompensationFailing("act1");
        action("act2", 99, false); // 3 次重试耗尽
        Playbook pb = playbook("pb1", "act1", "act2");
        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);

        assertThat(finished.status()).isEqualTo(JobStatus.FAILED);
        assertThat(finished.completedSteps()).isEqualTo(1);
    }

    @Test
    void actionNotFound_throwsNotFound() {
        Playbook pb = playbook("pb1", "ghost"); // 无对应 action
        assertThatThrownBy(() -> engine.runPlaybook(runFor(pb), pb))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void backoffMs_initialDoublingCapped() {
        InMemoryWorkflowEngine e = new InMemoryWorkflowEngine(store, executor,
                new SoarProperties(3, 1000, 30000));
        assertThat(e.backoffMs(1)).isEqualTo(1000); // 1000 * 2^0
        assertThat(e.backoffMs(2)).isEqualTo(2000); // 1000 * 2^1
        assertThat(e.backoffMs(3)).isEqualTo(4000); // 1000 * 2^2
        assertThat(e.backoffMs(6)).isEqualTo(30000); // 32000 被 max 截断
    }

    @Test
    void backoffMs_floorAtFirstAttemptAndZeroSafe() {
        // attempt<=1 → exp=0 → initial；零初始不阻塞
        InMemoryWorkflowEngine e = new InMemoryWorkflowEngine(store, executor,
                new SoarProperties(3, 0, 10));
        assertThat(e.backoffMs(1)).isZero();
        assertThat(e.backoffMs(0)).isZero(); // Math.max(0, -1)=0
    }
}

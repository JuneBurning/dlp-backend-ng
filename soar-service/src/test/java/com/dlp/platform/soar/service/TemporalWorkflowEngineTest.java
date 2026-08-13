package com.dlp.platform.soar.service;

import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.soar.config.SoarProperties;
import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;
import com.dlp.platform.soar.repository.SoarStore;
import com.dlp.platform.soar.workflow.PlaybookRunInput;
import com.dlp.platform.soar.workflow.PlaybookRunOutcome;
import com.dlp.platform.soar.workflow.PlaybookWorkflow;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TemporalWorkflowEngine} 单元测试。
 *
 * <p>用 mock {@link WorkflowClient}（接口可 mock）隔离 Temporal server：使
 * {@code newWorkflowStub(...)} 返回受控的 {@link PlaybookWorkflow} 桩，
 * 验证 {@code runPlaybook} 的动作预加载（缺失即快速失败）、outcome→PlaybookRun 映射、
 * 最终态写回 {@link SoarStore}。{@link WorkflowOptions} 构造不需 server。
 *
 * <p>真实 Temporal 工作流执行（含 retry/saga）由 {@code TemporalPlaybookWorkflowTest}
 * （{@code TestWorkflowEnvironment}）端到端覆盖。
 */
@ExtendWith(MockitoExtension.class)
class TemporalWorkflowEngineTest {

    private static final String TENANT = "t1";
    private static final String TASK_QUEUE = "soar-test";

    @Mock
    private WorkflowClient client;
    @Mock
    private SoarStore store;
    @Mock
    private PlaybookWorkflow stub;

    private SoarProperties props;
    private TemporalWorkflowEngine engine;

    @BeforeEach
    void setup() {
        props = new SoarProperties(3, 1, 10);
        engine = new TemporalWorkflowEngine(client, store, props, TASK_QUEUE);
    }

    private Action action(String id) {
        return new Action(id, TENANT, id, List.of(), 0, false);
    }

    private Playbook playbook(String id, String... actionIds) {
        List<Playbook.PlaybookStep> steps = java.util.stream.IntStream.range(0, actionIds.length)
                .mapToObj(i -> new Playbook.PlaybookStep(actionIds[i], Map.of()))
                .toList();
        return new Playbook(id, TENANT, id, steps);
    }

    private PlaybookRun runFor(Playbook pb) {
        return new PlaybookRun("job-" + pb.playbookId(), TENANT, pb.playbookId(), "inc-" + pb.playbookId(),
                JobStatus.RUNNING, pb.steps().size(), 0, null, Instant.now(), null);
    }

    private void stubWorkflowStub() {
        when(client.newWorkflowStub(eq(PlaybookWorkflow.class), any(WorkflowOptions.class)))
                .thenReturn(stub);
    }

    @Test
    void runPlaybook_completedOutcome_persistsCompletedRun() {
        Playbook pb = playbook("pb1", "act1", "act2");
        when(store.findAction(TENANT, "act1")).thenReturn(Optional.of(action("act1")));
        when(store.findAction(TENANT, "act2")).thenReturn(Optional.of(action("act2")));
        stubWorkflowStub();
        when(stub.runPlaybook(any(PlaybookRunInput.class)))
                .thenReturn(new PlaybookRunOutcome(JobStatus.COMPLETED, 2, null));

        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);

        assertThat(finished.status()).isEqualTo(JobStatus.COMPLETED);
        assertThat(finished.completedSteps()).isEqualTo(2);
        assertThat(finished.lastError()).isNull();

        ArgumentCaptor<PlaybookRun> captor = ArgumentCaptor.forClass(PlaybookRun.class);
        verify(store).putJob(captor.capture());
        PlaybookRun persisted = captor.getValue();
        assertThat(persisted.status()).isEqualTo(JobStatus.COMPLETED);
        assertThat(persisted.completedSteps()).isEqualTo(2);
        assertThat(persisted.finishedAt()).isNotNull();
    }

    @Test
    void runPlaybook_failedOutcome_persistsFailedRun() {
        Playbook pb = playbook("pb1", "act1");
        when(store.findAction(TENANT, "act1")).thenReturn(Optional.of(action("act1")));
        stubWorkflowStub();
        when(stub.runPlaybook(any(PlaybookRunInput.class)))
                .thenReturn(new PlaybookRunOutcome(JobStatus.FAILED, 0, "boom"));

        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);

        assertThat(finished.status()).isEqualTo(JobStatus.FAILED);
        assertThat(finished.completedSteps()).isZero();
        assertThat(finished.lastError()).isEqualTo("boom");
        verify(store).putJob(any(PlaybookRun.class));
    }

    @Test
    void runPlaybook_compensatedOutcome_persistsCompensatedRun() {
        Playbook pb = playbook("pb1", "act1", "act2");
        when(store.findAction(TENANT, "act1")).thenReturn(Optional.of(action("act1")));
        when(store.findAction(TENANT, "act2")).thenReturn(Optional.of(action("act2")));
        stubWorkflowStub();
        when(stub.runPlaybook(any(PlaybookRunInput.class)))
                .thenReturn(new PlaybookRunOutcome(JobStatus.COMPENSATED, 1, "act2 failed"));

        PlaybookRun finished = engine.runPlaybook(runFor(pb), pb);

        assertThat(finished.status()).isEqualTo(JobStatus.COMPENSATED);
        assertThat(finished.completedSteps()).isEqualTo(1);
    }

    @Test
    void runPlaybook_missingAction_throwsNotFoundAndDoesNotStartWorkflow() {
        Playbook pb = playbook("pb1", "ghost");
        when(store.findAction(TENANT, "ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> engine.runPlaybook(runFor(pb), pb))
                .isInstanceOf(NotFoundException.class);

        // 缺失动作应在创建工作流前快速失败，避免启动无效工作流
        verify(client, never()).newWorkflowStub(eq(PlaybookWorkflow.class), any(WorkflowOptions.class));
        verify(store, never()).putJob(any(PlaybookRun.class));
    }

    @Test
    void runPlaybook_preloadsAllActionsIntoInput() {
        Playbook pb = playbook("pb1", "act1", "act2");
        when(store.findAction(TENANT, "act1")).thenReturn(Optional.of(action("act1")));
        when(store.findAction(TENANT, "act2")).thenReturn(Optional.of(action("act2")));
        stubWorkflowStub();
        when(stub.runPlaybook(any(PlaybookRunInput.class)))
                .thenReturn(new PlaybookRunOutcome(JobStatus.COMPLETED, 2, null));

        engine.runPlaybook(runFor(pb), pb);

        ArgumentCaptor<PlaybookRunInput> input = ArgumentCaptor.forClass(PlaybookRunInput.class);
        verify(stub).runPlaybook(input.capture());
        PlaybookRunInput in = input.getValue();
        assertThat(in.jobId()).isEqualTo("job-pb1");
        assertThat(in.tenantId()).isEqualTo(TENANT);
        assertThat(in.actions()).containsKeys("act1", "act2");
        assertThat(in.retryMaxAttempts()).isEqualTo(3);
        assertThat(in.retryInitialMs()).isEqualTo(1L);
        assertThat(in.retryMaxMs()).isEqualTo(10L);
    }

    @Test
    void runPlaybook_usesConfiguredTaskQueueInWorkflowId() {
        Playbook pb = playbook("pb1", "act1");
        when(store.findAction(TENANT, "act1")).thenReturn(Optional.of(action("act1")));
        stubWorkflowStub();
        when(stub.runPlaybook(any(PlaybookRunInput.class)))
                .thenReturn(new PlaybookRunOutcome(JobStatus.COMPLETED, 1, null));

        engine.runPlaybook(runFor(pb), pb);

        ArgumentCaptor<WorkflowOptions> opts = ArgumentCaptor.forClass(WorkflowOptions.class);
        verify(client).newWorkflowStub(eq(PlaybookWorkflow.class), opts.capture());
        assertThat(opts.getValue().getTaskQueue()).isEqualTo(TASK_QUEUE);
        assertThat(opts.getValue().getWorkflowId()).isEqualTo("playbook-job-pb1");
    }
}

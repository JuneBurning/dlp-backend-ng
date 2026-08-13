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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Temporal 版工作流引擎（design.md §4.12/§8：SOAR 编排引擎=Temporal）。
 * 激活：{@code dlp.soar.engine.provider=temporal}（需 {@link TemporalConfiguration} 提供 {@link WorkflowClient} Bean）。
 * 同步阻塞执行：{@code WorkflowClient.newWorkflowStub(...).runPlaybook(input)} 阻塞至工作流完成，
 * 保持与 {@link InMemoryWorkflowEngine} 一致的同步 {@code runPlaybook} 契约。
 */
@Component
@ConditionalOnMissingBean(WorkflowEngine.class)
@ConditionalOnProperty(prefix = "dlp.soar.engine", name = "provider", havingValue = "temporal")
public class TemporalWorkflowEngine implements WorkflowEngine {

    private static final Logger log = LoggerFactory.getLogger(TemporalWorkflowEngine.class);

    private final WorkflowClient client;
    private final SoarStore store;
    private final SoarProperties props;
    private final String taskQueue;

    public TemporalWorkflowEngine(WorkflowClient client, SoarStore store, SoarProperties props,
                                  @Value("${dlp.soar.temporal.task-queue:soar-playbooks}") String taskQueue) {
        this.client = client;
        this.store = store;
        this.props = props;
        this.taskQueue = taskQueue;
        log.info("Temporal 工作流引擎就绪 taskQueue={} retryMaxAttempts={}", taskQueue, props.retryMaxAttempts());
    }

    @Override
    public PlaybookRun runPlaybook(PlaybookRun run, Playbook playbook) {
        Map<String, Action> actions = preloadActions(run.tenantId(), playbook);
        PlaybookRunInput input = new PlaybookRunInput(
                run.jobId(), run.tenantId(), playbook.steps(), actions,
                props.retryMaxAttempts(), props.retryInitialMs(), props.retryMaxMs());

        PlaybookWorkflow stub = client.newWorkflowStub(PlaybookWorkflow.class,
                WorkflowOptions.newBuilder()
                        .setWorkflowId("playbook-" + run.jobId())
                        .setTaskQueue(taskQueue)
                        .build());
        // 同步阻塞：调用工作流方法直至完成（Temporal 默认 newWorkflowStub 为阻塞语义）
        PlaybookRunOutcome outcome = stub.runPlaybook(input);

        PlaybookRun finished = withStatus(run, outcome.status(), outcome.completedSteps(), outcome.error());
        store.putJob(finished);
        if (outcome.status() == JobStatus.COMPLETED) {
            log.info("playbook(Temporal) 完成 jobId={}", run.jobId());
        } else {
            log.warn("playbook(Temporal) 终结 jobId={} status={} error={}",
                    run.jobId(), outcome.status(), outcome.error());
        }
        return finished;
    }

    /** 预加载所有步骤动作——工作流内不再访问 DB（确定性）。缺失动作快速失败。 */
    private Map<String, Action> preloadActions(String tenantId, Playbook playbook) {
        Map<String, Action> actions = new LinkedHashMap<>();
        for (Playbook.PlaybookStep step : playbook.steps()) {
            Action action = store.findAction(tenantId, step.actionId())
                    .orElseThrow(() -> new NotFoundException("动作不存在：" + step.actionId()));
            actions.put(step.actionId(), action);
        }
        return actions;
    }

    private static PlaybookRun withStatus(PlaybookRun run, JobStatus status, int completed, String error) {
        return new PlaybookRun(run.jobId(), run.tenantId(), run.playbookId(), run.incidentId(),
                status, run.totalSteps(), completed, error, run.startedAt(), Instant.now());
    }
}

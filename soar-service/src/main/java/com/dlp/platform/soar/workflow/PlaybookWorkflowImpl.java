package com.dlp.platform.soar.workflow;

import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Playbook;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Workflow;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@link PlaybookWorkflow} 实现：逐步骤执行动作，失败由 Temporal RetryOptions 自动重试，
 * 重试耗尽（{@link ActivityFailure}）后逆序补偿（saga），最终状态 ∈ {completed, failed, compensated}
 * （Req 8.8/8.9/8.10；与 {@code InMemoryWorkflowEngine} 语义对齐）。
 *
 * <p>重试参数：maximumAttempts=retryMaxAttempts，initialInterval=retryInitialMs，
 * maximumInterval=retryMaxMs，backoffCoefficient=2.0（等价内存引擎的 initial*2^(attempt-1) capped）。
 * 补偿活动 maximumAttempts=1（单次补偿尝试，等价内存引擎 compensate(...,1)）。
 */
public class PlaybookWorkflowImpl implements PlaybookWorkflow {

    @Override
    public PlaybookRunOutcome runPlaybook(PlaybookRunInput input) {
        ActivityOptions execOpts = ActivityOptions.newBuilder()
                .setStartToCloseTimeout(Duration.ofMinutes(1))
                .setRetryOptions(RetryOptions.newBuilder()
                        .setMaximumAttempts(input.retryMaxAttempts())
                        .setInitialInterval(Duration.ofMillis(input.retryInitialMs()))
                        .setMaximumInterval(Duration.ofMillis(input.retryMaxMs()))
                        .setBackoffCoefficient(2.0)
                        .build())
                .build();
        ActivityOptions compOpts = ActivityOptions.newBuilder()
                .setStartToCloseTimeout(Duration.ofMinutes(1))
                .setRetryOptions(RetryOptions.newBuilder()
                        .setMaximumAttempts(1)
                        .build())
                .build();
        PlaybookActivities exec = Workflow.newActivityStub(PlaybookActivities.class, execOpts);
        PlaybookActivities comp = Workflow.newActivityStub(PlaybookActivities.class, compOpts);

        List<Playbook.PlaybookStep> done = new ArrayList<>();
        int completed = 0;
        for (Playbook.PlaybookStep step : input.steps()) {
            Action action = input.actions().get(step.actionId());
            try {
                exec.executeAction(action, step.params());
                done.add(step);
                completed++;
            } catch (ActivityFailure e) {
                String error = messageOf(e);
                if (done.isEmpty()) {
                    return new PlaybookRunOutcome(JobStatus.FAILED, completed, error);
                }
                boolean compOk = compensate(comp, input.actions(), done);
                return new PlaybookRunOutcome(compOk ? JobStatus.COMPENSATED : JobStatus.FAILED, completed, error);
            }
        }
        return new PlaybookRunOutcome(JobStatus.COMPLETED, completed, null);
    }

    /** 逆序补偿已完成步骤；任一补偿失败则整体失败（Req 8.10）。 */
    private boolean compensate(PlaybookActivities comp, Map<String, Action> actions,
                               List<Playbook.PlaybookStep> done) {
        for (int i = done.size() - 1; i >= 0; i--) {
            Playbook.PlaybookStep step = done.get(i);
            Action action = actions.get(step.actionId());
            try {
                comp.compensateAction(action, step.params());
            } catch (ActivityFailure e) {
                return false;
            }
        }
        return true;
    }

    private static String messageOf(ActivityFailure e) {
        if (e.getCause() != null && e.getCause().getMessage() != null) {
            return e.getCause().getMessage();
        }
        return e.getMessage();
    }
}

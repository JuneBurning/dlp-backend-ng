package com.dlp.platform.soar.service;

import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.soar.config.SoarProperties;
import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;
import com.dlp.platform.soar.repository.SoarStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 内存版工作流引擎（默认兜底）。同步逐步骤执行，失败指数退避重试，耗尽后逆序补偿（saga）。
 * 激活：{@code dlp.soar.engine.provider=inmem}（缺省）。
 */
@Component
@ConditionalOnMissingBean(WorkflowEngine.class)
@ConditionalOnProperty(prefix = "dlp.soar.engine", name = "provider", havingValue = "inmem", matchIfMissing = true)
public class InMemoryWorkflowEngine implements WorkflowEngine {

    private static final Logger log = LoggerFactory.getLogger(InMemoryWorkflowEngine.class);

    private final SoarStore store;
    private final ActionExecutor executor;
    private final SoarProperties props;

    public InMemoryWorkflowEngine(SoarStore store, ActionExecutor executor, SoarProperties props) {
        this.store = store;
        this.executor = executor;
        this.props = props;
    }

    @Override
    public PlaybookRun runPlaybook(PlaybookRun run, Playbook playbook) {
        int completed = 0;
        List<Playbook.PlaybookStep> done = new ArrayList<>();
        for (Playbook.PlaybookStep step : playbook.steps()) {
            Action action = store.findAction(run.tenantId(), step.actionId())
                    .orElseThrow(() -> new NotFoundException("动作不存在：" + step.actionId()));
            try {
                executeWithRetry(action, step.params());
                done.add(step);
                completed++;
            } catch (ActionFailedException e) {
                JobStatus finalStatus;
                if (done.isEmpty()) {
                    finalStatus = JobStatus.FAILED; // 首步即失败，无可补偿
                } else {
                    boolean compOk = compensate(run.tenantId(), done);
                    finalStatus = compOk ? JobStatus.COMPENSATED : JobStatus.FAILED;
                }
                PlaybookRun finished = withStatus(run, finalStatus, completed, e.getMessage());
                store.putJob(finished);
                log.warn("playbook 终结 jobId={} status={} error={}", run.jobId(), finalStatus, e.getMessage());
                return finished;
            }
        }
        PlaybookRun finished = withStatus(run, JobStatus.COMPLETED, completed, null);
        store.putJob(finished);
        log.info("playbook 完成 jobId={}", run.jobId());
        return finished;
    }

    /**
     * 指数退避重试执行单步动作（Req 8.9：最多 maxAttempts 次，初始 initial、倍增 2、上限 max）。
     */
    private void executeWithRetry(Action action, Map<String, Object> params) {
        for (int attempt = 1; attempt <= props.retryMaxAttempts(); attempt++) {
            try {
                executor.execute(action, params, attempt);
                return;
            } catch (ActionFailedException e) {
                if (attempt == props.retryMaxAttempts()) {
                    throw e;
                }
                sleep(backoffMs(attempt));
            }
        }
    }

    /**
     * 退避延迟：initial * 2^(attempt-1)，上限 max（Req 8.9）。
     */
    public long backoffMs(int attempt) {
        int exp = Math.max(0, attempt - 1);
        long delay = props.retryInitialMs() << exp;
        return Math.min(delay, props.retryMaxMs());
    }

    /**
     * 补偿事务（saga）：逆序对已完成步骤调用动作补偿；任一补偿失败则整体失败（Req 8.10）。
     */
    private boolean compensate(String tenantId, List<Playbook.PlaybookStep> done) {
        for (int i = done.size() - 1; i >= 0; i--) {
            Playbook.PlaybookStep step = done.get(i);
            Action action = store.findAction(tenantId, step.actionId()).orElse(null);
            if (action == null) {
                log.warn("补偿失败：动作不存在 actionId={}", step.actionId());
                return false;
            }
            try {
                executor.compensate(action, step.params(), 1);
                log.info("补偿步骤 tenantId={} actionId={}", tenantId, step.actionId());
            } catch (ActionFailedException e) {
                log.warn("补偿失败 tenantId={} actionId={} reason={}", tenantId, step.actionId(), e.getMessage());
                return false;
            }
        }
        return true;
    }

    private static PlaybookRun withStatus(PlaybookRun run, JobStatus status, int completed, String error) {
        return new PlaybookRun(run.jobId(), run.tenantId(), run.playbookId(), run.incidentId(),
                status, run.totalSteps(), completed, error, run.startedAt(), Instant.now());
    }

    private void sleep(long ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

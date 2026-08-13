package com.dlp.platform.soar.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.soar.api.ActionResult;
import com.dlp.platform.soar.api.ExecuteActionRequest;
import com.dlp.platform.soar.api.JobStatusResponse;
import com.dlp.platform.soar.api.RegisterIntegrationRequest;
import com.dlp.platform.soar.api.TriggerPlaybookRequest;
import com.dlp.platform.soar.api.TriggerResult;
import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Integration;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;
import com.dlp.platform.soar.repository.IdempotencyStore;
import com.dlp.platform.soar.repository.SoarStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * SOAR 服务（Req 8.1–8.10）。
 */
@Service
public class SoarService {

    private static final Logger log = LoggerFactory.getLogger(SoarService.class);

    private final SoarStore store;
    private final WorkflowEngine engine;
    private final ActionExecutor executor;
    private final IdempotencyStore idempotency;
    private final TenantGuard guard;

    public SoarService(SoarStore store, WorkflowEngine engine, ActionExecutor executor,
                       IdempotencyStore idempotency, TenantGuard guard) {
        this.store = store;
        this.engine = engine;
        this.executor = executor;
        this.idempotency = idempotency;
        this.guard = guard;
    }

    /** 注册第三方集成（Req 8.7）。 */
    public Integration registerIntegration(RegisterIntegrationRequest req) {
        String tenantId = guard.currentTenantId();
        Integration integration = new Integration(UUID.randomUUID().toString(), tenantId, req.name(), req.config());
        store.putIntegration(integration);
        log.info("注册集成 tenantId={} id={} name={}", tenantId, integration.integrationId(), req.name());
        return integration;
    }

    /** 触发 playbook（Req 8.1/8.2）：校验 playbook 与事件上下文存在，启动 run 返回 jobId。 */
    public TriggerResult triggerPlaybook(TriggerPlaybookRequest req) {
        String tenantId = guard.currentTenantId();
        Playbook playbook = store.findPlaybook(tenantId, req.playbookId())
                .orElseThrow(() -> new NotFoundException("playbook 不存在：" + req.playbookId()));
        String incidentId = stringFrom(req.incidentCtx(), "incidentId");
        if (incidentId == null || incidentId.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "incidentCtx 缺失 incidentId");
        }
        // 幂等：同一 (tenant, playbook, incident) 重复触发返回同一 job（告警重试不重复执行）
        Optional<String> existingJob = idempotency.existingJobId(tenantId, req.playbookId(), incidentId);
        if (existingJob.isPresent()) {
            PlaybookRun prior = store.findJob(tenantId, existingJob.get())
                    .orElseThrow(() -> new NotFoundException("幂等 job 不存在：" + existingJob.get()));
            log.info("触发幂等命中 tenantId={} playbookId={} jobId={} status={}",
                    tenantId, req.playbookId(), prior.jobId(), prior.status());
            return new TriggerResult(prior.jobId(), prior.status());
        }
        PlaybookRun run = new PlaybookRun(UUID.randomUUID().toString(), tenantId, playbook.playbookId(),
                incidentId, JobStatus.PENDING, playbook.steps().size(), 0, null, Instant.now(), null);
        store.putJob(run);
        idempotency.remember(tenantId, req.playbookId(), incidentId, run.jobId());
        PlaybookRun finished = engine.runPlaybook(run, playbook);
        return new TriggerResult(finished.jobId(), finished.status());
    }

    /** 执行单次动作（Req 8.3/8.4）：参数校验失败拒绝且不改状态。 */
    public ActionResult executeAction(ExecuteActionRequest req) {
        String tenantId = guard.currentTenantId();
        Action action = store.findAction(tenantId, req.actionId())
                .orElseThrow(() -> new NotFoundException("动作不存在：" + req.actionId()));
        validateParams(action, req.params());
        try {
            executor.execute(action, req.params() == null ? Map.of() : req.params(), 1);
            return new ActionResult(action.actionId(), true, "ok");
        } catch (ActionFailedException e) {
            return new ActionResult(action.actionId(), false, e.getMessage());
        }
    }

    /** 查询任务状态（Req 8.5/8.6）。 */
    public JobStatusResponse getJobStatus(String jobId) {
        String tenantId = guard.currentTenantId();
        PlaybookRun run = store.findJob(tenantId, jobId)
                .orElseThrow(() -> new NotFoundException("任务不存在：" + jobId));
        return new JobStatusResponse(jobId, run.status(), run.totalSteps(), run.completedSteps(), run.lastError());
    }

    private void validateParams(Action action, Map<String, Object> params) {
        if (action.requiredParams().isEmpty()) {
            return;
        }
        Map<String, Object> p = params == null ? Map.of() : params;
        for (String required : action.requiredParams()) {
            if (!p.containsKey(required)) {
                throw new ValidationException(ErrorCode.MISSING_PARAMETER, "缺失必填参数：" + required);
            }
        }
    }

    private static String stringFrom(Map<String, Object> map, String key) {
        if (map == null) {
            return null;
        }
        Object v = map.get(key);
        return v == null ? null : String.valueOf(v);
    }
}

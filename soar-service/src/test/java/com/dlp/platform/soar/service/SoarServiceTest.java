package com.dlp.platform.soar.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.soar.api.ActionResult;
import com.dlp.platform.soar.api.ExecuteActionRequest;
import com.dlp.platform.soar.api.JobStatusResponse;
import com.dlp.platform.soar.api.TriggerPlaybookRequest;
import com.dlp.platform.soar.api.TriggerResult;
import com.dlp.platform.soar.config.SoarProperties;
import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Integration;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.repository.InMemoryIdempotencyStore;
import com.dlp.platform.soar.repository.InMemorySoarStore;
import com.dlp.platform.soar.repository.SoarStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * SOAR 服务单元测试（Req 8.1–8.10 的边界与错误分支）。
 */
class SoarServiceTest {

    private static final String TENANT = "t1";

    private SoarStore store;
    private InMemoryActionExecutor executor;
    private WorkflowEngine engine;
    private SoarService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        store = new InMemorySoarStore();
        executor = new InMemoryActionExecutor();
        SoarProperties props = new SoarProperties(3, 0, 10);
        engine = new InMemoryWorkflowEngine(store, executor, props);
        service = new SoarService(store, engine, executor, new InMemoryIdempotencyStore(),
                new TenantGuard(new InMemorySecurityAuditAlerter()));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private Action action(String id, int failFirstN, boolean permanentFail, List<String> requiredParams) {
        Action a = new Action(id, TENANT, id, requiredParams, failFirstN, permanentFail);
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

    @Test
    void triggerPlaybook_playbookNotFound_rejected() {
        assertThatThrownBy(() -> service.triggerPlaybook(
                new TriggerPlaybookRequest("missing", Map.of("incidentId", "inc1"))))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void triggerPlaybook_missingIncidentId_rejected() {
        playbook("pb1", "act1");
        action("act1", 0, false, List.of());
        assertThatThrownBy(() -> service.triggerPlaybook(new TriggerPlaybookRequest("pb1", Map.of())))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
    }

    @Test
    void triggerPlaybook_allStepsSucceed_completes() {
        action("act1", 0, false, List.of());
        action("act2", 0, false, List.of());
        playbook("pb1", "act1", "act2");
        TriggerResult result = service.triggerPlaybook(new TriggerPlaybookRequest("pb1", Map.of("incidentId", "inc1")));
        assertThat(result.status()).isEqualTo(JobStatus.COMPLETED);
        assertThat(service.getJobStatus(result.jobId()).completedSteps()).isEqualTo(2);
    }

    @Test
    void triggerPlaybook_stepFailsAfterRetries_compensated() {
        action("act1", 0, false, List.of());                 // 成功
        action("act2", 99, false, List.of());                // 永远失败前 99 次 → 3 次重试耗尽
        playbook("pb1", "act1", "act2");
        TriggerResult result = service.triggerPlaybook(new TriggerPlaybookRequest("pb1", Map.of("incidentId", "inc1")));
        assertThat(result.status()).isEqualTo(JobStatus.COMPENSATED);
        JobStatusResponse status = service.getJobStatus(result.jobId());
        assertThat(status.completedSteps()).isEqualTo(1); // act1 完成
    }

    @Test
    void triggerPlaybook_firstStepFails_failed() {
        action("act1", 0, true, List.of()); // 永久失败
        playbook("pb1", "act1");
        TriggerResult result = service.triggerPlaybook(new TriggerPlaybookRequest("pb1", Map.of("incidentId", "inc1")));
        assertThat(result.status()).isEqualTo(JobStatus.FAILED);
        assertThat(service.getJobStatus(result.jobId()).completedSteps()).isZero();
    }

    @Test
    void triggerPlaybook_compensationFails_failed() {
        // act1 正向成功但其补偿失败；act2 正向失败 → 补偿 act1 失败 → 最终 FAILED
        action("act1", 0, false, List.of());
        executor.markCompensationFailing("act1");
        action("act2", 99, false, List.of());
        playbook("pb1", "act1", "act2");
        TriggerResult result = service.triggerPlaybook(new TriggerPlaybookRequest("pb1", Map.of("incidentId", "inc1")));
        assertThat(result.status()).isEqualTo(JobStatus.FAILED);
        assertThat(service.getJobStatus(result.jobId()).completedSteps()).isEqualTo(1);
    }

    @Test
    void executeAction_paramValidation_rejected() {
        action("act1", 0, false, List.of("target"));
        assertThatThrownBy(() -> service.executeAction(new ExecuteActionRequest("act1", Map.of())))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void executeAction_happy_success() {
        action("act1", 0, false, List.of("target"));
        ActionResult r = service.executeAction(new ExecuteActionRequest("act1", Map.of("target", "x")));
        assertThat(r.success()).isTrue();
    }

    @Test
    void executeAction_fails_returnsFailureResult() {
        action("act1", 0, true, List.of());
        ActionResult r = service.executeAction(new ExecuteActionRequest("act1", Map.of()));
        assertThat(r.success()).isFalse();
    }

    @Test
    void getJobStatus_notFound_rejected() {
        assertThatThrownBy(() -> service.getJobStatus("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void registerIntegration_happy() {
        Integration integration = service.registerIntegration(
                new com.dlp.platform.soar.api.RegisterIntegrationRequest("slack", Map.of("url", "https://x")));
        assertThat(integration.integrationId()).isNotBlank();
        assertThat(integration.name()).isEqualTo("slack");
    }

    @Test
    void backoffSequence_initialDoublingCapped() {
        InMemoryWorkflowEngine e = new InMemoryWorkflowEngine(store, executor, new SoarProperties(3, 1000, 30000));
        assertThat(e.backoffMs(1)).isEqualTo(1000);
        assertThat(e.backoffMs(2)).isEqualTo(2000);
        assertThat(e.backoffMs(3)).isEqualTo(4000);
        assertThat(e.backoffMs(6)).isEqualTo(30000); // 32000 被上限截断
    }
}

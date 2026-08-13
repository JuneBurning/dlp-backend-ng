package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DlpSimulateApi.PublishPolicyPayload;
import com.dlp.platform.dlp.dlpapi.api.DlpSimulateApi.SimulationReport;
import com.dlp.platform.dlp.dlpapi.api.DlpSimulateApi.StartSimulationPayload;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyEntity;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DLP 策略模拟服务单元测试（simulate match + publish + tenant isolation）。
 * 纯单元：mock JPA 策略仓储；真 PolicyRuleMatcher + EventBus + TenantGuard + ObjectMapper。
 */
@ExtendWith(MockitoExtension.class)
class DlpSimulateServiceTest {

    private static final String TENANT = "t-sim";

    @Mock
    private DlpPolicyJpaRepository policyRepo;

    private PolicyRuleMatcher matcher;
    private InMemoryEventBus eventBus;
    private TenantGuard guard;
    private DlpSimulateService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        matcher = new PolicyRuleMatcher(new ObjectMapper());
        eventBus = new InMemoryEventBus();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new DlpSimulateService(policyRepo, matcher, eventBus, guard, new ObjectMapper());
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private DlpPolicyEntity policyEntity(String id, String tenantId, String name, String dataCategory, int priority) {
        DlpPolicyEntity e = new DlpPolicyEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setPolicyName(name);
        e.setDataCategory(dataCategory);
        e.setPolicyMode("block");
        e.setAction("block");
        e.setPriority(priority);
        e.setStatus(1);
        e.setCurrentVersion(1);
        return e;
    }

    // ---- startSimulation ----

    @Test
    void startSimulation_notFound_rejected() {
        when(policyRepo.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.startSimulation("missing",
                new StartSimulationPayload(null, null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void startSimulation_tenantMismatch_rejected() {
        when(policyRepo.findById("p-1")).thenReturn(
                Optional.of(policyEntity("p-1", "other", "策略A", "财务数据", 80)));

        assertThatThrownBy(() -> service.startSimulation("p-1",
                new StartSimulationPayload(null, null, null)))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void startSimulation_happy_returnsCompletedTaskWithHits() {
        when(policyRepo.findById("p-1")).thenReturn(
                Optional.of(policyEntity("p-1", TENANT, "财务策略", "财务数据", 80)));

        Map<String, Object> r = service.startSimulation("p-1",
                new StartSimulationPayload(null, null, null));

        assertThat(r.get("status")).isEqualTo("completed");
        assertThat(String.valueOf(r.get("taskId"))).startsWith("sim-");
        assertThat(String.valueOf(r.get("message"))).contains("命中");
    }

    @Test
    void startSimulation_nonFinancialPolicy_mayProduceFewerHits() {
        when(policyRepo.findById("p-2")).thenReturn(
                Optional.of(policyEntity("p-2", TENANT, "PII保护", "PII", 70)));

        Map<String, Object> r = service.startSimulation("p-2",
                new StartSimulationPayload(null, null, null));

        assertThat(r.get("status")).isEqualTo("completed");
    }

    // ---- getProgress ----

    @Test
    void getProgress_unknownTask_returnsRunning() {
        var task = service.getProgress("p-1", "sim-unknown");

        assertThat(task.status()).isEqualTo("running");
        assertThat(task.progress()).isZero();
    }

    @Test
    void getProgress_knownTask_returnsCompleted() {
        when(policyRepo.findById("p-1")).thenReturn(
                Optional.of(policyEntity("p-1", TENANT, "财务策略", "财务数据", 80)));
        Map<String, Object> started = service.startSimulation("p-1", new StartSimulationPayload(null, null, null));
        String taskId = String.valueOf(started.get("taskId"));

        var task = service.getProgress("p-1", taskId);

        assertThat(task.status()).isEqualTo("completed");
        assertThat(task.progress()).isEqualTo(100);
    }

    // ---- getReport ----

    @Test
    void getReport_unknownTask_rejected() {
        assertThatThrownBy(() -> service.getReport("p-1", "sim-unknown"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getReport_happy_returnsReport() {
        when(policyRepo.findById("p-1")).thenReturn(
                Optional.of(policyEntity("p-1", TENANT, "财务策略", "财务数据", 80)));
        Map<String, Object> started = service.startSimulation("p-1", new StartSimulationPayload(null, null, null));
        String taskId = String.valueOf(started.get("taskId"));

        SimulationReport report = service.getReport("p-1", taskId);

        assertThat(report.taskId()).isEqualTo(taskId);
        assertThat(report.policyId()).isEqualTo("p-1");
        assertThat(report.hitCount()).isGreaterThan(0);
        assertThat(report.hits()).hasSize(report.hitCount());
    }

    // ---- publish ----

    @Test
    void publish_notFound_rejected() {
        when(policyRepo.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.publish("missing", "sim-1",
                new PublishPolicyPayload("备注", "admin")))
                .isInstanceOf(NotFoundException.class);
        assertThat(eventBus.messageCount(Topics.POLICY_UPDATES)).isZero();
    }

    @Test
    void publish_happy_publishesEvent() {
        when(policyRepo.findById("p-1")).thenReturn(
                Optional.of(policyEntity("p-1", TENANT, "策略A", "财务数据", 80)));

        Map<String, Object> r = service.publish("p-1", "sim-1",
                new PublishPolicyPayload("备注", "admin"));

        assertThat(r.get("success")).isEqualTo(true);
        assertThat(r.get("policyId")).isEqualTo("p-1");
        assertThat(r.get("taskId")).isEqualTo("sim-1");
        assertThat(eventBus.messageCount(Topics.POLICY_UPDATES)).isEqualTo(1);
        verify(policyRepo).findById("p-1");
    }

    @Test
    void publish_nullPayload_stillSucceeds() {
        when(policyRepo.findById("p-1")).thenReturn(
                Optional.of(policyEntity("p-1", TENANT, "策略A", "财务数据", 80)));

        Map<String, Object> r = service.publish("p-1", "sim-1", null);

        assertThat(r.get("success")).isEqualTo(true);
        assertThat(eventBus.messageCount(Topics.POLICY_UPDATES)).isEqualTo(1);
    }

    // ---- severity derivation ----

    @Test
    void startSimulation_criticalPriority_producesCriticalSeverityHits() {
        when(policyRepo.findById("p-1")).thenReturn(
                Optional.of(policyEntity("p-1", TENANT, "财务策略", "财务数据", 95)));

        Map<String, Object> started = service.startSimulation("p-1", new StartSimulationPayload(null, null, null));
        String taskId = String.valueOf(started.get("taskId"));

        SimulationReport report = service.getReport("p-1", taskId);

        assertThat(report.hits()).isNotEmpty();
        assertThat(report.hits().get(0).severity()).isEqualTo("critical");
    }
}

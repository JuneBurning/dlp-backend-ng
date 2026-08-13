package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.enums.PolicyStatus;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventQuery;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryGraphStore;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.CreateSensitiveScanTaskPayload;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.PageResult;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.ScanResultRecord;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.SensitiveScanFinding;
import com.dlp.platform.dlp.dlpapi.api.SensitiveScanApi.SensitiveScanTask;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DLP 敏感扫描服务单元测试（task/finding CRUD + start/transition/insight + tenant isolation）。
 * 纯单元：mock JPA 仓储 + AgentRegistry + DlpPolicyService；真 in-mem EventBus/ObjectStore/GraphStore/EventSearchStore + PolicyRuleMatcher + TenantGuard。
 */
@ExtendWith(MockitoExtension.class)
class SensitiveScanServiceTest {

    private static final String TENANT = "t-scan2";

    @Mock
    private com.dlp.platform.dlp.dlpapi.repository.ScanTaskJpaRepository taskRepo;
    @Mock
    private com.dlp.platform.dlp.dlpapi.repository.ScanFindingJpaRepository findingRepo;
    @Mock
    private AgentRegistry agentRegistry;
    @Mock
    private DlpPolicyService policyService;

    private InMemoryEventBus eventBus;
    private InMemoryObjectStore objectStore;
    private InMemoryGraphStore graphStore;
    private InMemoryEventStore eventStore;
    private PolicyRuleMatcher matcher;
    private TenantGuard guard;
    private SensitiveScanService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        eventBus = new InMemoryEventBus();
        objectStore = new InMemoryObjectStore();
        graphStore = new InMemoryGraphStore();
        eventStore = new InMemoryEventStore();
        matcher = new PolicyRuleMatcher(new ObjectMapper());
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new SensitiveScanService(taskRepo, findingRepo, eventBus, objectStore,
                graphStore, eventStore, matcher, agentRegistry, policyService, guard, new ObjectMapper());
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity task(String id, String tenantId, String name, String status) {
        com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity t = new com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity();
        t.setId(id);
        t.setTenantId(tenantId);
        t.setName(name);
        t.setStatus(status);
        t.setExecutionMode("immediate");
        t.setStrategyMode("full");
        t.setEvidenceMode("summary");
        t.setProgress(0);
        t.setTargetCount(0);
        t.setCompletedTargetCount(0);
        t.setScannedFiles(0L);
        t.setScannedBytes(0L);
        t.setFindingCount(0);
        t.setHighRiskFindingCount(0);
        t.setAgentIds("[]");
        t.setCreatedBy("admin");
        t.setCreatedAt(Instant.now());
        return t;
    }

    private com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity finding(String id, String tenantId, String taskId, String severity) {
        com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity f = new com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity();
        f.setId(id);
        f.setTaskId(taskId);
        f.setTenantId(tenantId);
        f.setAgentId("a-1");
        f.setCategory("block_alert");
        f.setConfidence(0.9);
        f.setFilePath("/财务/薪酬.xlsx");
        f.setRuleId("dr-1");
        f.setRuleName("身份证号");
        f.setSeverity(severity);
        f.setMaskedSnippet("敏感内容片段");
        f.setFoundAt(Instant.now());
        return f;
    }

    private AgentSummary agent(String id, String host) {
        return new AgentSummary(id, TENANT, host, "Windows", "1.2.0", "online", 1,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-03-10T08:00:00Z"));
    }

    // ---- tasks ----

    @Test
    void tasks_filtersByKeywordAndStatus() {
        com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity a = task("t-1", TENANT, "财务扫描", "draft");
        com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity b = task("t-2", TENANT, "代码扫描", "running");
        when(taskRepo.findByTenantId(TENANT)).thenReturn(List.of(a, b));

        PageResult<SensitiveScanTask> r = service.tasks("财务", 1, 20, null);

        assertThat(r.total()).isEqualTo(1);
        assertThat(r.list().get(0).name()).isEqualTo("财务扫描");
    }

    @Test
    void tasks_tenantIsolation_onlyOwn() {
        when(taskRepo.findByTenantId(TENANT)).thenReturn(List.of(task("t-1", TENANT, "扫描", "draft")));

        PageResult<SensitiveScanTask> r = service.tasks(null, 1, 20, null);

        assertThat(r.total()).isEqualTo(1);
        verify(taskRepo).findByTenantId(TENANT);
    }

    // ---- create ----

    @Test
    void create_nullName_rejected() {
        assertThatThrownBy(() -> service.create(new CreateSensitiveScanTaskPayload(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(ValidationException.class);
        verify(taskRepo, never()).save(any());
    }

    @Test
    void create_happy_savesWithDefaults() {
        var payload = new CreateSensitiveScanTaskPayload(
                "财务扫描", null, null, null, "rp-1", "1.0",
                List.of("/财务"), List.of("*.xlsx"), null,
                100, 4, 30, null, null, "admin", null, null);

        SensitiveScanTask result = service.create(payload);

        assertThat(result.name()).isEqualTo("财务扫描");
        assertThat(result.status()).isEqualTo("draft");
        assertThat(result.executionMode()).isEqualTo("immediate");
        assertThat(result.rulePackId()).isEqualTo("rp-1");
        verify(taskRepo).save(any());
    }

    // ---- detail ----

    @Test
    void detail_found() {
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(task("t-1", TENANT, "扫描", "draft")));
        assertThat(service.detail("t-1")).isNotNull();
    }

    @Test
    void detail_notFound_returnsNull() {
        when(taskRepo.findById("missing")).thenReturn(Optional.empty());
        assertThat(service.detail("missing")).isNull();
    }

    @Test
    void detail_tenantMismatch_returnsNull() {
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(task("t-1", "other", "扫描", "draft")));
        assertThat(service.detail("t-1")).isNull();
    }

    // ---- targets ----

    @Test
    void targets_notFound_rejected() {
        when(taskRepo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.targets("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void targets_happy_returnsAgentProgress() {
        com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity t = task("t-1", TENANT, "扫描", "running");
        t.setAgentIds(null); // 空 → 全部 agent
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(t));
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a-1", "host-1"), agent("a-2", "host-2")));

        var result = service.targets("t-1");

        assertThat(result).hasSize(2);
        assertThat(result).extracting(tg -> tg.agentId()).contains("a-1", "a-2");
    }

    // ---- findings ----

    @Test
    void findings_filtersBySeverityAndKeyword() {
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(task("t-1", TENANT, "扫描", "running")));
        com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity f1 = finding("f-1", TENANT, "t-1", "high");
        com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity f2 = finding("f-2", TENANT, "t-1", "critical");
        when(findingRepo.findByTaskId("t-1")).thenReturn(List.of(f1, f2));

        PageResult<SensitiveScanFinding> r = service.findings("t-1", null, "critical", 1, 20);

        assertThat(r.total()).isEqualTo(1);
        assertThat(r.list().get(0).severity()).isEqualTo("critical");
    }

    @Test
    void findings_taskNotFound_rejected() {
        when(taskRepo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.findings("missing", null, null, 1, 20))
                .isInstanceOf(NotFoundException.class);
    }

    // ---- events ----

    @Test
    void events_happy_returns5Events() {
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(task("t-1", TENANT, "扫描", "running")));

        var events = service.events("t-1");

        assertThat(events).hasSize(5);
    }

    // ---- library ----

    @Test
    void library_filtersByKeywordAndLevel() {
        com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity f1 = finding("f-1", TENANT, "t-1", "critical");
        // f2 用不含"薪酬"关键词的不同路径
        com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity f2 = finding("f-2", TENANT, "t-1", "high");
        f2.setFilePath("/docs/readme.md");
        f2.setRuleName("手机号");
        when(findingRepo.findByTenantId(TENANT)).thenReturn(List.of(f1, f2));

        PageResult<ScanResultRecord> r = service.library("薪酬", null, null, null, null, 1, 20);

        assertThat(r.total()).isEqualTo(1);
    }

    @Test
    void librarySummary_countsBySeverity() {
        com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity f1 = finding("f-1", TENANT, "t-1", "critical");
        com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity f2 = finding("f-2", TENANT, "t-1", "high");
        when(findingRepo.findByTenantId(TENANT)).thenReturn(List.of(f1, f2));

        var summary = service.librarySummary();

        assertThat(summary.total()).isEqualTo(2);
        assertThat(summary.highSensitive()).isEqualTo(1); // critical 计入 highSensitive（同 critical 计数）
    }

    // ---- start ----

    @Test
    void start_notFound_rejected() {
        when(taskRepo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.start("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void start_tenantMismatch_rejected() {
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(task("t-1", "other", "扫描", "draft")));
        assertThatThrownBy(() -> service.start("t-1")).isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void start_happy_matchesPolicyAndPublishesEvent() {
        com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity t = task("t-1", TENANT, "财务扫描", "draft");
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(t));
        // 预置一条 file 通道遥测，payload 含 "财务" → 命中关键词策略
        TelemetryEvent ev = new TelemetryEvent("e-1", TENANT, Channel.FILE, Instant.now(),
                new TelemetryEvent.EventSource("a-1", "host-1", "u-alice", "10.0.0.1"),
                Map.of("filePath", "/财务/年报.xlsx", "content", "财务 敏感数据", "fileSize", 1024),
                Map.of());
        eventStore.persist(ev);
        // 策略关键词 "财务"，severity high，score 80
        Policy policy = new Policy("p-1", TENANT, Channel.FILE,
                "{\"keywords\":[\"财务\"],\"severity\":\"high\",\"score\":80}",
                1, PolicyStatus.PUBLISHED);
        when(policyService.enabledBusPolicies()).thenReturn(List.of(policy));
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a-1", "host-1")));

        SensitiveScanTask result = service.start("t-1");

        assertThat(result.status()).isEqualTo("completed");
        assertThat(result.findingCount()).isEqualTo(1);
        assertThat(result.scannedFiles()).isEqualTo(1);
        verify(findingRepo).save(any());
        assertThat(eventBus.messageCount("scan-progress-t-1")).isEqualTo(1);
    }

    @Test
    void start_noMatchingPolicy_producesNoFindings() {
        com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity t = task("t-1", TENANT, "扫描", "draft");
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(t));
        TelemetryEvent ev = new TelemetryEvent("e-1", TENANT, Channel.FILE, Instant.now(),
                new TelemetryEvent.EventSource("a-1", "host-1", "u-alice", "10.0.0.1"),
                Map.of("filePath", "/docs/readme.md", "content", "公开内容"),
                Map.of());
        eventStore.persist(ev);
        when(policyService.enabledBusPolicies()).thenReturn(List.of());
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a-1", "host-1")));

        SensitiveScanTask result = service.start("t-1");

        assertThat(result.findingCount()).isZero();
        verify(findingRepo, never()).save(any());
    }

    // ---- pause / resume / cancel ----

    @Test
    void pause_happy_setsPaused() {
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(task("t-1", TENANT, "扫描", "running")));

        SensitiveScanTask result = service.pause("t-1");

        assertThat(result.status()).isEqualTo("paused");
        assertThat(eventBus.messageCount(Topics.POLICY_UPDATES)).isEqualTo(1);
    }

    @Test
    void resume_happy_setsRunningAndProgress() {
        com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity t = task("t-1", TENANT, "扫描", "paused");
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(t));

        SensitiveScanTask result = service.resume("t-1");

        assertThat(result.status()).isEqualTo("running");
        assertThat(result.startedAt()).isNotNull();
    }

    @Test
    void cancel_happy_setsCancelledAndFinishedAt() {
        com.dlp.platform.dlp.dlpapi.repository.ScanTaskEntity t = task("t-1", TENANT, "扫描", "running");
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(t));

        SensitiveScanTask result = service.cancel("t-1");

        assertThat(result.status()).isEqualTo("cancelled");
        assertThat(result.finishedAt()).isNotNull();
    }

    // ---- streamEvents ----

    @Test
    void streamEvents_happy_returnsConnectedAndTask() {
        when(taskRepo.findById("t-1")).thenReturn(Optional.of(task("t-1", TENANT, "扫描", "running")));

        var events = service.streamEvents("t-1");

        assertThat(events).hasSize(2);
        assertThat(events.get(0).type()).isEqualTo("connected");
        assertThat(events.get(1).type()).isEqualTo("task_updated");
    }

    @Test
    void streamEvents_unknownTask_returnsNullTaskDto() {
        when(taskRepo.findById("missing")).thenReturn(Optional.empty());

        var events = service.streamEvents("missing");

        assertThat(events).hasSize(2);
        assertThat(events.get(1).payload()).isNull();
    }

    // ---- findingInsight ----

    @Test
    void findingInsight_notFound_rejected() {
        when(findingRepo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.findingInsight("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void findingInsight_tenantMismatch_rejected() {
        when(findingRepo.findById("f-1")).thenReturn(Optional.of(finding("f-1", "other", "t-1", "high")));
        assertThatThrownBy(() -> service.findingInsight("f-1"))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void findingInsight_happy_returnsEvidenceAndLineage() {
        when(findingRepo.findById("f-1")).thenReturn(Optional.of(finding("f-1", TENANT, "t-1", "high")));

        var result = service.findingInsight("f-1");

        assertThat(result.findingId()).isEqualTo("f-1");
        assertThat(result.matchedEvidence()).hasSize(1);
        assertThat(result.matchedEvidence().get(0).fieldValue()).contains("敏感内容");
        assertThat(result.dataLineage()).isNotNull();
        assertThat(objectStore.count()).isGreaterThan(0);
    }

    @Test
    void findingInsight_lineageFromGraphStore_includesNodes() {
        // 预置一条 file 血缘关系
        graphStore.addRelationship(new com.dlp.platform.common.model.Relationship(
                "file:/x.xlsx", "file:/y.xlsx", TENANT,
                com.dlp.platform.common.enums.RelType.DERIVE, 1.0, Instant.now()));
        com.dlp.platform.dlp.dlpapi.repository.ScanFindingEntity f = finding("f-1", TENANT, "t-1", "high");
        f.setFilePath("/x.xlsx");
        when(findingRepo.findById("f-1")).thenReturn(Optional.of(f));

        var result = service.findingInsight("f-1");

        assertThat(result.dataLineage().upstream()).isNotEmpty();
    }

    // ---- findingRemediation ----

    @Test
    void findingRemediation_notFound_rejected() {
        when(findingRepo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.findingRemediation("missing", "remediate-block"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void findingRemediation_happy_persistsAndReturnsSuccess() {
        when(findingRepo.findById("f-1")).thenReturn(Optional.of(finding("f-1", TENANT, "t-1", "high")));

        var result = service.findingRemediation("f-1", "remediate-block");

        assertThat(result.actionId()).isEqualTo("remediate-block");
        assertThat(result.success()).isTrue();
        assertThat(objectStore.count()).isEqualTo(1);
    }
}

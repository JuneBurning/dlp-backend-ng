package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.AlertRule;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.AlertRuleListResponse;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.AlertRuleTestResult;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.BatchDeletePayload;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.BatchOperationResult;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.BatchTogglePayload;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.CreateAlertRulePayload;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.ExportResult;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.ImportPayload;
import com.dlp.platform.dlp.dlpapi.api.AlertRuleApi.ImportResult;
import com.dlp.platform.dlp.dlpapi.repository.AlertRuleEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertRuleJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.AlertRuleVersionEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertRuleVersionJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 告警规则服务单元测试（JPA 仓库 mock；TenantGuard/JsonSupport 真实）。
 */
@ExtendWith(MockitoExtension.class)
class AlertRuleServiceTest {

    private static final String TENANT = "t1";
    private static final String OTHER_TENANT = "t2";

    @Mock
    AlertRuleJpaRepository repo;
    @Mock
    AlertRuleVersionJpaRepository versionRepo;

    private TenantGuard guard;
    private JsonSupport json;
    private AlertRuleService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req"));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        json = new JsonSupport(new ObjectMapper());
        service = new AlertRuleService(repo, versionRepo, guard, json);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AlertRuleEntity ruleEntity(String id, String name, String severity, boolean enabled, String tenantId) {
        AlertRuleEntity e = new AlertRuleEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setName(name);
        e.setSeverity(severity);
        e.setLifecycle("published");
        e.setEnabled(enabled);
        e.setVersion(1);
        e.setHitCount(5);
        e.setCreatedBy("admin");
        e.setLastUpdatedBy("admin");
        e.setCreatedAt(Instant.parse("2024-01-01T00:00:00Z"));
        e.setUpdatedAt(Instant.parse("2024-01-01T00:00:00Z"));
        return e;
    }

    private CreateAlertRulePayload payload(String name) {
        return new CreateAlertRulePayload(name, "desc", "threshold", "high", "published", true,
                List.of("endpoint"), List.of("tag1"), null, null, null, null, null, null, null, null);
    }

    @Test
    void create_happy_persistsAndReturnsRule() {
        AlertRule r = service.create(payload("rule-A"));
        assertThat(r.name()).isEqualTo("rule-A");
        assertThat(r.severity()).isEqualTo("high");
        assertThat(r.enabled()).isTrue();
        assertThat(r.version()).isEqualTo(1);
        verify(repo).save(any(AlertRuleEntity.class));
        verify(versionRepo).save(any(AlertRuleVersionEntity.class));
    }

    @Test
    void create_blankName_rejected() {
        assertThatThrownBy(() -> service.create(payload("  "))).isInstanceOf(ValidationException.class);
    }

    @Test
    void create_nullPayload_rejected() {
        assertThatThrownBy(() -> service.create(null)).isInstanceOf(ValidationException.class);
    }

    @Test
    void list_filtersAndComputesStats() {
        AlertRuleEntity r1 = ruleEntity("r1", "rule-one", "high", true, TENANT);
        AlertRuleEntity r2 = ruleEntity("r2", "rule-two", "low", false, TENANT);
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(r1, r2));

        AlertRuleListResponse resp = service.list(null, null, null, null, null, null, 1, 20);
        assertThat(resp.items()).hasSize(2);
        assertThat(resp.total()).isEqualTo(2);
        assertThat(resp.stats().total()).isEqualTo(2);
        assertThat(resp.stats().enabled()).isEqualTo(1L);
        // bySource field actually carries severity counts (see AlertRuleService.list)
        assertThat(resp.stats().bySource()).containsEntry("high", 1L).containsEntry("low", 1L);

        AlertRuleListResponse filtered = service.list(null, null, "high", null, null, null, 1, 20);
        assertThat(filtered.items()).hasSize(1);
        assertThat(filtered.items().get(0).id()).isEqualTo("r1");
    }

    @Test
    void list_keywordMatchesNameOrDescription() {
        AlertRuleEntity r1 = ruleEntity("r1", "USB规则", "high", true, TENANT);
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(r1));
        AlertRuleListResponse resp = service.list("USB", null, null, null, null, null, 1, 20);
        assertThat(resp.items()).hasSize(1);
    }

    @Test
    void detail_notFound_throws() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void detail_crossTenant_throws() {
        when(repo.findById("x")).thenReturn(Optional.of(ruleEntity("x", "n", "high", true, OTHER_TENANT)));
        assertThatThrownBy(() -> service.detail("x")).isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void update_happy_incrementsVersion() {
        AlertRuleEntity e = ruleEntity("r1", "rule-one", "medium", true, TENANT);
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        var r = service.update("r1", payload("rule-renamed"));
        assertThat(r).containsEntry("success", true);
        assertThat(e.getName()).isEqualTo("rule-renamed");
        assertThat(e.getVersion()).isEqualTo(2);
        verify(versionRepo).save(any(AlertRuleVersionEntity.class));
    }

    @Test
    void delete_happy_removesEntity() {
        AlertRuleEntity e = ruleEntity("r1", "n", "high", true, TENANT);
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        var r = service.delete("r1");
        assertThat(r).containsEntry("success", true);
        verify(repo).delete(e);
    }

    @Test
    void toggle_happy_setsEnabledAndBumpsVersion() {
        AlertRuleEntity e = ruleEntity("r1", "n", "high", true, TENANT);
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        var r = service.toggle("r1", false);
        assertThat(r).containsEntry("enabled", false).containsEntry("success", true);
        assertThat(e.getEnabled()).isFalse();
        assertThat(e.getVersion()).isEqualTo(2);
    }

    @Test
    void changeLifecycle_happy_updatesField() {
        AlertRuleEntity e = ruleEntity("r1", "n", "high", true, TENANT);
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        var r = service.changeLifecycle("r1", "deprecated");
        assertThat(r).containsEntry("lifecycle", "deprecated");
        assertThat(e.getLifecycle()).isEqualTo("deprecated");
    }

    @Test
    void test_happy_returnsSignalsAndRecommendation() {
        AlertRuleEntity e = ruleEntity("r1", "n", "critical", true, TENANT);
        e.setHitCount(7);
        e.setActions("{\"0\":{\"type\":\"block\"}}");
        e.setValidation("{\"falsePositiveRate\":\"0.05\"}");
        e.setSources("[\"endpoint\",\"gateway\"]");
        e.setConditionGroup("{\"conditions\":[{\"field\":\"src_ip\"},{\"field\":\"dst_port\"}]}");
        when(repo.findById("r1")).thenReturn(Optional.of(e));

        AlertRuleTestResult result = service.test("r1", "24h");

        assertThat(result.estimatedAlerts()).isEqualTo(7);
        assertThat(result.expectedAction()).isEqualTo("block");
        assertThat(result.falsePositiveRate()).isEqualTo("0.05");
        assertThat(result.timeRange()).isEqualTo("24h");
        assertThat(result.matchedSignals()).contains("endpoint", "gateway", "src_ip", "dst_port");
        assertThat(result.recommendation()).contains("阻断");
    }

    @Test
    void rollback_happy_appliesSnapshotFromVersion() {
        AlertRuleEntity e = ruleEntity("r1", "current", "high", true, TENANT);
        e.setVersion(3);
        when(repo.findById("r1")).thenReturn(Optional.of(e));

        AlertRuleVersionEntity v2 = new AlertRuleVersionEntity();
        v2.setRuleId("r1");
        v2.setVersion(2);
        v2.setSnapshot("{\"name\":\"old-name\",\"severity\":\"low\",\"enabled\":false}");
        when(versionRepo.findByRuleId("r1")).thenReturn(List.of(v2));

        AlertRule r = service.rollback("r1", 2);

        assertThat(r.name()).isEqualTo("old-name");
        assertThat(r.severity()).isEqualTo("low");
        assertThat(r.enabled()).isFalse();
        assertThat(e.getVersion()).isEqualTo(4);
        verify(repo).save(e);
    }

    @Test
    void rollback_versionNotFound_throws() {
        AlertRuleEntity e = ruleEntity("r1", "n", "high", true, TENANT);
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        when(versionRepo.findByRuleId("r1")).thenReturn(List.of());
        assertThatThrownBy(() -> service.rollback("r1", 99)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void batchToggle_partialSuccessOnMissingId() {
        AlertRuleEntity e = ruleEntity("r1", "n", "high", true, TENANT);
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        when(repo.findById("missing")).thenReturn(Optional.empty());

        BatchOperationResult result = service.batchToggle(new BatchTogglePayload(List.of("r1", "missing"), true));

        assertThat(result.success()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(e.getEnabled()).isTrue();
    }

    @Test
    void batchToggle_nullPayload_rejected() {
        assertThatThrownBy(() -> service.batchToggle(null)).isInstanceOf(ValidationException.class);
    }

    @Test
    void batchDelete_removesFoundAndReportsMissing() {
        AlertRuleEntity e = ruleEntity("r1", "n", "high", true, TENANT);
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        when(repo.findById("missing")).thenReturn(Optional.empty());

        BatchOperationResult result = service.batchDelete(new BatchDeletePayload(List.of("r1", "missing")));

        assertThat(result.success()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        verify(repo).delete(e);
    }

    @Test
    void exportRules_allWhenIdsNull() {
        AlertRuleEntity r1 = ruleEntity("r1", "n1", "high", true, TENANT);
        AlertRuleEntity r2 = ruleEntity("r2", "n2", "low", false, TENANT);
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(r1, r2));

        ExportResult result = service.exportRules(null);

        assertThat(result.data()).hasSize(2);
        assertThat(result.total()).isEqualTo(2);
    }

    @Test
    void exportRules_filtersByIds() {
        AlertRuleEntity r1 = ruleEntity("r1", "n1", "high", true, TENANT);
        AlertRuleEntity r2 = ruleEntity("r2", "n2", "low", false, TENANT);
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(r1, r2));

        ExportResult result = service.exportRules(List.of("r1"));

        assertThat(result.data()).hasSize(1);
        assertThat(result.data().get(0).id()).isEqualTo("r1");
    }

    @Test
    void importRules_happy_importsAll() {
        ImportResult result = service.importRules(new ImportPayload(List.of(payload("r-a"), payload("r-b"))));
        assertThat(result.imported()).isEqualTo(2);
        assertThat(result.skipped()).isZero();
    }

    @Test
    void importRules_nullPayload_rejected() {
        assertThatThrownBy(() -> service.importRules(null)).isInstanceOf(ValidationException.class);
    }

    @Test
    void versions_returnsSortedByVersionDesc() {
        AlertRuleEntity e = ruleEntity("r1", "n", "high", true, TENANT);
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        AlertRuleVersionEntity v1 = new AlertRuleVersionEntity();
        v1.setRuleId("r1");
        v1.setVersion(1);
        v1.setChangeType("created");
        v1.setSnapshot("{}");
        AlertRuleVersionEntity v2 = new AlertRuleVersionEntity();
        v2.setRuleId("r1");
        v2.setVersion(2);
        v2.setChangeType("updated");
        v2.setSnapshot("{}");
        when(versionRepo.findByRuleId("r1")).thenReturn(List.of(v1, v2));

        var result = service.versions("r1");

        assertThat(result).hasSize(2);
        assertThat(result.get(0).version()).isEqualTo(2);
        assertThat(result.get(1).version()).isEqualTo(1);
    }
}

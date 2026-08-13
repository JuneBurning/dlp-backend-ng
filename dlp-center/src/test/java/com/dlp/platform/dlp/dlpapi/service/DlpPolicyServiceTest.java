package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicy;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicyBatchStatusPayload;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicyImportPayload;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.DlpPolicyPayload;
import com.dlp.platform.dlp.dlpapi.api.DlpPolicyApi.VersionListResult;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyEntity;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyVersionEntity;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyVersionJpaRepository;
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
 * DLP 策略服务单元测试（CRUD/publish/simulate/tenant isolation）。
 * 纯单元：mock JPA 仓储；真 EventBus + TenantGuard + ObjectMapper。
 */
@ExtendWith(MockitoExtension.class)
class DlpPolicyServiceTest {

    private static final String TENANT = "t-policy";

    @Mock
    private DlpPolicyJpaRepository repo;
    @Mock
    private DlpPolicyVersionJpaRepository versionRepo;

    private InMemoryEventBus eventBus;
    private TenantGuard guard;
    private DlpPolicyService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        eventBus = new InMemoryEventBus();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new DlpPolicyService(repo, versionRepo, eventBus, guard, new ObjectMapper());
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    // ---- create ----

    @Test
    void create_happy_savesAndReturnsPolicy() {
        DlpPolicyPayload payload = new DlpPolicyPayload(
                "财务外发策略", "data", "block", "财务保护", "[]", "{}", "{}",
                "财务数据", "block", 80, 1);

        DlpPolicy result = service.create(payload);

        assertThat(result.id()).isNotNull();
        assertThat(result.policyName()).isEqualTo("财务外发策略");
        assertThat(result.status()).isEqualTo(1);
        assertThat(result.enabled()).isTrue();
        verify(repo).save(any(DlpPolicyEntity.class));
    }

    @Test
    void create_defaultStatusEnabledWhenPayloadNull() {
        DlpPolicy result = service.create(null);

        assertThat(result.status()).isEqualTo(1);
        assertThat(result.enabled()).isTrue();
        verify(repo).save(any(DlpPolicyEntity.class));
    }

    // ---- detail ----

    @Test
    void detail_found_returnsDto() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 1)));

        DlpPolicy result = service.detail("p-1");

        assertThat(result).isNotNull();
        assertThat(result.id()).isEqualTo("p-1");
        assertThat(result.policyName()).isEqualTo("策略A");
    }

    @Test
    void detail_notFound_returnsNull() {
        when(repo.findById("missing")).thenReturn(Optional.empty());

        assertThat(service.detail("missing")).isNull();
    }

    @Test
    void detail_tenantMismatch_returnsNull() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", "other", "策略A", 1)));

        assertThat(service.detail("p-1")).isNull();
    }

    // ---- update ----

    @Test
    void update_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update("missing",
                new DlpPolicyPayload("n", "data", "block", null, null, null, null, null, null, null, null)))
                .isInstanceOf(NotFoundException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void update_tenantMismatch_rejected() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", "other", "策略A", 1)));

        assertThatThrownBy(() -> service.update("p-1",
                new DlpPolicyPayload("新名", null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void update_happy_appliesPayload() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 1)));

        DlpPolicy result = service.update("p-1",
                new DlpPolicyPayload("新名称", "data", "alert", "描述", null, null, null, null, null, 90, 0));

        assertThat(result.policyName()).isEqualTo("新名称");
        assertThat(result.status()).isZero();
        assertThat(result.enabled()).isFalse();
        verify(repo).save(any(DlpPolicyEntity.class));
    }

    // ---- delete ----

    @Test
    void delete_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete("missing"))
                .isInstanceOf(NotFoundException.class);
        verify(repo, never()).delete(any());
    }

    @Test
    void delete_happy() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 1)));

        Map<String, Object> r = service.delete("p-1");

        assertThat(r.get("success")).isEqualTo(true);
        assertThat(r.get("id")).isEqualTo("p-1");
        verify(repo).delete(any(DlpPolicyEntity.class));
    }

    // ---- enable / disable ----

    @Test
    void enable_setsStatusOne() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 0)));

        DlpPolicy result = service.enable("p-1");

        assertThat(result.status()).isEqualTo(1);
        assertThat(result.enabled()).isTrue();
    }

    @Test
    void disable_setsStatusZero() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 1)));

        DlpPolicy result = service.disable("p-1");

        assertThat(result.status()).isZero();
        assertThat(result.enabled()).isFalse();
    }

    // ---- clone ----

    @Test
    void clone_happy_createsDisabledCopy() {
        DlpPolicyEntity src = entity("p-1", TENANT, "源策略", 1);
        src.setDataCategory("财务数据");
        src.setPolicyMode("block");
        src.setAction("block");
        src.setPriority(80);
        when(repo.findById("p-1")).thenReturn(Optional.of(src));

        DlpPolicy result = service.clone("p-1", "克隆策略");

        assertThat(result.policyName()).isEqualTo("克隆策略");
        assertThat(result.status()).isZero();
        assertThat(result.enabled()).isFalse();
        assertThat(result.dataCategory()).isEqualTo("财务数据");
        verify(repo).save(any(DlpPolicyEntity.class));
    }

    @Test
    void clone_blankName_usesDefaultSuffix() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "源策略", 1)));

        DlpPolicy result = service.clone("p-1", "  ");

        assertThat(result.policyName()).isEqualTo("源策略 (副本)");
    }

    // ---- publish ----

    @Test
    void publish_happy_bumpsVersionAndPublishesEvent() {
        DlpPolicyEntity e = entity("p-1", TENANT, "策略A", 1);
        e.setCurrentVersion(2);
        when(repo.findById("p-1")).thenReturn(Optional.of(e));
        when(versionRepo.findByPolicyId("p-1")).thenReturn(List.of());

        Map<String, Object> r = service.publish("p-1", "首次发布");

        assertThat(r.get("version")).isEqualTo(3);
        assertThat(r.get("policyId")).isEqualTo("p-1");
        verify(versionRepo).save(any(DlpPolicyVersionEntity.class));
        assertThat(eventBus.messageCount(Topics.POLICY_UPDATES)).isEqualTo(1);
    }

    @Test
    void publish_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.publish("missing", null))
                .isInstanceOf(NotFoundException.class);
        assertThat(eventBus.messageCount(Topics.POLICY_UPDATES)).isZero();
    }

    // ---- rollback ----

    @Test
    void rollback_targetVersionNull_rejected() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 1)));

        assertThatThrownBy(() -> service.rollback("p-1", null, null))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
    }

    @Test
    void rollback_versionNotFound_rejected() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 1)));
        when(versionRepo.findByPolicyId("p-1")).thenReturn(List.of());

        assertThatThrownBy(() -> service.rollback("p-1", 5, null))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void rollback_happy_setsCurrentVersion() {
        DlpPolicyEntity e = entity("p-1", TENANT, "策略A", 1);
        when(repo.findById("p-1")).thenReturn(Optional.of(e));
        DlpPolicyVersionEntity v = new DlpPolicyVersionEntity();
        v.setId("v-1");
        v.setPolicyId("p-1");
        v.setVersion(1);
        v.setPublishedAt(Instant.now());
        when(versionRepo.findByPolicyId("p-1")).thenReturn(List.of(v));

        Map<String, Object> r = service.rollback("p-1", 1, "回滚");

        assertThat(r.get("targetVersion")).isEqualTo(1);
        verify(repo).save(any(DlpPolicyEntity.class));
    }

    // ---- versions ----

    @Test
    void versions_returnsSortedDesc() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 1)));
        DlpPolicyVersionEntity v1 = versionEntity("v1", "p-1", 1);
        DlpPolicyVersionEntity v2 = versionEntity("v2", "p-1", 2);
        when(versionRepo.findByPolicyId("p-1")).thenReturn(List.of(v1, v2));

        VersionListResult result = service.versions("p-1");

        assertThat(result.total()).isEqualTo(2);
        assertThat(result.items()).extracting(v -> v.version()).containsExactly(2, 1);
    }

    // ---- batchStatus ----

    @Test
    void batchStatus_emptyIds_rejected() {
        assertThatThrownBy(() -> service.batchStatus(new DlpPolicyBatchStatusPayload(List.of(), "enabled")))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
    }

    @Test
    void batchStatus_partialFailed_reportsFailedIds() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 0)));
        when(repo.findById("p-missing")).thenReturn(Optional.empty());

        Map<String, Object> r = service.batchStatus(
                new DlpPolicyBatchStatusPayload(List.of("p-1", "p-missing"), "enabled"));

        assertThat(r.get("success")).isEqualTo(1);
        assertThat(r.get("failed")).isEqualTo(1);
        assertThat(r.get("failedIds")).isEqualTo(List.of("p-missing"));
    }

    // ---- export / import ----

    @Test
    void exportPolicy_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.exportPolicy("missing"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void exportPolicy_happy() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 1)));

        Map<String, Object> r = service.exportPolicy("p-1");

        assertThat(r.get("policy")).isNotNull();
        assertThat(r.get("formatVersion")).isEqualTo("1.0");
    }

    @Test
    void importPolicies_happy_countsImported() {
        DlpPolicyPayload p1 = new DlpPolicyPayload("策略1", "data", "block", null, null, null, null, null, null, null, null);
        DlpPolicyPayload p2 = new DlpPolicyPayload("策略2", "data", "alert", null, null, null, null, null, null, null, null);

        Map<String, Object> r = service.importPolicies(new DlpPolicyImportPayload(p1, List.of(p2)));

        assertThat(r.get("imported")).isEqualTo(2);
        assertThat(r.get("success")).isEqualTo(true);
    }

    // ---- templates ----

    @Test
    void templates_filtersByGroup() {
        List<?> compliance = service.templates("compliance", null);
        assertThat(compliance).hasSize(2);

        List<?> all = service.templates(null, null);
        assertThat(all).hasSize(6);
    }

    @Test
    void templates_filtersByKeyword() {
        List<?> result = service.templates(null, "USB");
        assertThat(result).hasSize(1);
    }

    // ---- list ----

    @Test
    void list_filtersByKeywordAndType() {
        DlpPolicyEntity a = entity("p-1", TENANT, "财务策略", 1);
        a.setPolicyType("data");
        DlpPolicyEntity b = entity("p-2", TENANT, "源代码策略", 1);
        b.setPolicyType("data");
        DlpPolicyEntity c = entity("p-3", TENANT, "其他", 0);
        c.setPolicyType("role");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(a, b, c));

        var result = service.list(1, 20, "财务", "data", null);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items()).extracting(DlpPolicy::policyName).containsExactly("财务策略");
    }

    @Test
    void list_tenantIsolation_onlyReturnsOwn() {
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(entity("p-1", TENANT, "策略A", 1)));

        var result = service.list(1, 20, null, null, null);

        assertThat(result.total()).isEqualTo(1);
        verify(repo).findByTenantId(TENANT);
    }

    // ---- enabledBusPolicies ----

    @Test
    void enabledBusPolicies_onlyReturnsEnabled() {
        DlpPolicyEntity on = entity("p-1", TENANT, "启用策略", 1);
        on.setDataCategory("财务数据");
        on.setPolicyMode("block");
        on.setPriority(90);
        DlpPolicyEntity off = entity("p-2", TENANT, "禁用策略", 0);
        when(repo.findAll()).thenReturn(List.of(on, off));

        List<Policy> policies = service.enabledBusPolicies();

        assertThat(policies).hasSize(1);
        assertThat(policies.get(0).policyId()).isEqualTo("p-1");
    }

    @Test
    void toBusPolicy_blockMode_criticalSeverity() {
        DlpPolicyEntity e = entity("p-1", TENANT, "策略A", 1);
        e.setPolicyMode("block");
        e.setDataCategory("财务数据");
        e.setPriority(95);

        Policy p = service.toBusPolicy(e);

        assertThat(p.ruleSpec()).contains("critical").contains("财务");
        assertThat(p.ruleSpec()).contains("\"score\":95");
    }

    // ---- actionContext ----

    @Test
    void actionContext_happy_returnsContext() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", TENANT, "策略A", 1)));

        var ctx = service.actionContext("p-1");

        assertThat(ctx.historyItems()).hasSize(1);
        assertThat(ctx.policyRows()).hasSize(2);
    }

    // ---- helpers ----

    private DlpPolicyEntity entity(String id, String tenantId, String name, int status) {
        DlpPolicyEntity e = new DlpPolicyEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setPolicyName(name);
        e.setPolicyType("data");
        e.setPolicyMode("alert");
        e.setStatus(status);
        e.setEnabled(status == 1);
        e.setTriggerCount(0);
        e.setCurrentVersion(1);
        e.setPriority(50);
        e.setCreatedAt(Instant.now());
        e.setUpdatedAt(Instant.now());
        return e;
    }

    private DlpPolicyVersionEntity versionEntity(String id, String policyId, int version) {
        DlpPolicyVersionEntity v = new DlpPolicyVersionEntity();
        v.setId(id);
        v.setPolicyId(policyId);
        v.setTenantId(TENANT);
        v.setVersion(version);
        v.setPublishedBy("admin");
        v.setPublishedAt(Instant.now());
        v.setStatus("active");
        return v;
    }
}

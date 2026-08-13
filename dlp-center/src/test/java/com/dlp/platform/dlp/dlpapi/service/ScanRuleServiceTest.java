package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.ScanRuleApi.CreateRulePackPayload;
import com.dlp.platform.dlp.dlpapi.api.ScanRuleApi.RulePack;
import com.dlp.platform.dlp.dlpapi.api.ScanRuleApi.TestResult;
import com.dlp.platform.dlp.dlpapi.api.ScanRuleApi.UpdateRulePackPayload;
import com.dlp.platform.dlp.dlpapi.repository.ScanRulePackEntity;
import com.dlp.platform.dlp.dlpapi.repository.ScanRulePackJpaRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DLP 扫描规则包服务单元测试（CRUD/test/clone/import/tenant isolation）。
 * 纯单元：mock JPA 仓储；真 PolicyRuleMatcher + TenantGuard + ObjectMapper。
 */
@ExtendWith(MockitoExtension.class)
class ScanRuleServiceTest {

    private static final String TENANT = "t-scan";

    @Mock
    private ScanRulePackJpaRepository repo;

    private PolicyRuleMatcher matcher;
    private TenantGuard guard;
    private ScanRuleService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, java.util.UUID.randomUUID().toString()));
        matcher = new PolicyRuleMatcher(new ObjectMapper());
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new ScanRuleService(repo, matcher, guard, new ObjectMapper());
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    // ---- list ----

    @Test
    void list_filtersByKeyword() {
        ScanRulePackEntity a = pack("rp-1", TENANT, "身份证检测", "PII", "draft");
        ScanRulePackEntity b = pack("rp-2", TENANT, "源代码检测", "data", "draft");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(a, b));

        var r = service.list("身份证", null, null);

        assertThat(r.total()).isEqualTo(1);
        assertThat(r.items().get(0).name()).isEqualTo("身份证检测");
    }

    @Test
    void list_filtersByCategoryAndStatus() {
        ScanRulePackEntity a = pack("rp-1", TENANT, "身份证检测", "PII", "draft");
        ScanRulePackEntity b = pack("rp-2", TENANT, "源代码检测", "data", "published");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(a, b));

        var r = service.list(null, "PII", "draft");
        assertThat(r.total()).isEqualTo(1);
    }

    @Test
    void list_usesContextTenantId() {
        when(repo.findByTenantId(TENANT)).thenReturn(List.of());
        service.list(null, null, null);
        verify(repo).findByTenantId(TENANT);
    }

    // ---- detail ----

    @Test
    void detail_found() {
        when(repo.findById("rp-1")).thenReturn(Optional.of(pack("rp-1", TENANT, "身份证检测", "PII", "draft")));

        RulePack result = service.detail("rp-1");

        assertThat(result).isNotNull();
        assertThat(result.name()).isEqualTo("身份证检测");
    }

    @Test
    void detail_notFound_returnsNull() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThat(service.detail("missing")).isNull();
    }

    @Test
    void detail_tenantMismatch_returnsNull() {
        when(repo.findById("rp-1")).thenReturn(Optional.of(pack("rp-1", "other", "身份证检测", "PII", "draft")));
        assertThat(service.detail("rp-1")).isNull();
    }

    // ---- create ----

    @Test
    void create_nullName_rejected() {
        assertThatThrownBy(() -> service.create(new CreateRulePackPayload(null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(ValidationException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void create_nullPayload_rejected() {
        assertThatThrownBy(() -> service.create(null))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void create_happy_savesWithDefaults() {
        var payload = new CreateRulePackPayload(
                "身份证检测", "身份证号 PII", "PII",
                List.of(Map.of("ruleId", "dr-1", "ruleName", "身份证号", "ruleType", "regex")),
                null, "high", null, "all", null, null);

        RulePack result = service.create(payload);

        assertThat(result.name()).isEqualTo("身份证检测");
        assertThat(result.category()).isEqualTo("PII");
        assertThat(result.status()).isEqualTo("draft");
        assertThat(result.version()).isEqualTo("0.1");
        assertThat(result.sensitivityLevel()).isEqualTo("high");
        verify(repo).save(any(ScanRulePackEntity.class));
    }

    // ---- update ----

    @Test
    void update_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update("missing", new UpdateRulePackPayload(
                null, null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void update_tenantMismatch_rejected() {
        when(repo.findById("rp-1")).thenReturn(Optional.of(pack("rp-1", "other", "x", "PII", "draft")));
        assertThatThrownBy(() -> service.update("rp-1", new UpdateRulePackPayload(
                "新名", null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void update_happy_appliesFields() {
        when(repo.findById("rp-1")).thenReturn(Optional.of(pack("rp-1", TENANT, "旧名", "PII", "draft")));

        var r = service.update("rp-1", new UpdateRulePackPayload(
                "新名", "新描述", "data", null, null, "critical", null, null, null, null, "published", "1.0"));

        assertThat(r.get("success")).isEqualTo(true);
        verify(repo).save(any(ScanRulePackEntity.class));
    }

    // ---- delete ----

    @Test
    void delete_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void delete_happy() {
        when(repo.findById("rp-1")).thenReturn(Optional.of(pack("rp-1", TENANT, "x", "PII", "draft")));
        var r = service.delete("rp-1");
        assertThat(r.get("success")).isEqualTo(true);
        verify(repo).delete(any(ScanRulePackEntity.class));
    }

    // ---- publish ----

    @Test
    void publish_happy_bumpsVersion() {
        ScanRulePackEntity e = pack("rp-1", TENANT, "x", "PII", "draft");
        e.setVersion("1.0");
        when(repo.findById("rp-1")).thenReturn(Optional.of(e));

        var r = service.publish("rp-1", "published");

        assertThat(r.get("version")).isEqualTo("1.1");
    }

    @Test
    void publish_customStatus() {
        ScanRulePackEntity e = pack("rp-1", TENANT, "x", "PII", "draft");
        when(repo.findById("rp-1")).thenReturn(Optional.of(e));

        service.publish("rp-1", "archived");

        verify(repo).save(any(ScanRulePackEntity.class));
    }

    // ---- test ----

    @Test
    void test_happy_matchesIdCardRule() {
        ScanRulePackEntity e = pack("rp-1", TENANT, "x", "PII", "draft");
        e.setRules("[{\"ruleId\":\"dr-1\",\"ruleName\":\"身份证号\",\"ruleType\":\"regex\"}]");
        when(repo.findById("rp-1")).thenReturn(Optional.of(e));

        TestResult result = service.test("rp-1", "身份证号 110101199003071234");

        assertThat(result.passed()).isTrue();
        assertThat(result.matchedRules()).contains("dr-1");
        assertThat(result.confidence()).isGreaterThan(0.85);
    }

    @Test
    void test_noMatch_returnsZeroConfidence() {
        ScanRulePackEntity e = pack("rp-1", TENANT, "x", "PII", "draft");
        e.setRules("[{\"ruleId\":\"dr-1\",\"ruleName\":\"身份证号\",\"ruleType\":\"regex\"}]");
        when(repo.findById("rp-1")).thenReturn(Optional.of(e));

        TestResult result = service.test("rp-1", "无任何敏感数据");

        assertThat(result.passed()).isFalse();
        assertThat(result.confidence()).isZero();
        assertThat(result.matchedRules()).isEmpty();
    }

    // ---- versions ----

    @Test
    void versions_returnsStaticVersions() {
        when(repo.findById("rp-1")).thenReturn(Optional.of(pack("rp-1", TENANT, "x", "PII", "draft")));

        var r = service.versions("rp-1");

        assertThat(r.total()).isEqualTo(2);
        assertThat(r.items()).extracting(v -> v.version()).contains("1.0", "0.9");
    }

    // ---- clone ----

    @Test
    void clone_happy_createsDraftCopy() {
        ScanRulePackEntity src = pack("rp-1", TENANT, "源", "PII", "published");
        src.setRules("[{}]");
        when(repo.findById("rp-1")).thenReturn(Optional.of(src));

        RulePack result = service.clone("rp-1", "克隆包");

        assertThat(result.name()).isEqualTo("克隆包");
        assertThat(result.status()).isEqualTo("draft");
        assertThat(result.version()).isEqualTo("0.1");
        verify(repo).save(any(ScanRulePackEntity.class));
    }

    // ---- export / import ----

    @Test
    void exportJson_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.exportJson("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void exportJson_happy() {
        when(repo.findById("rp-1")).thenReturn(Optional.of(pack("rp-1", TENANT, "x", "PII", "draft")));

        byte[] json = service.exportJson("rp-1");

        assertThat(json).isNotEmpty();
    }

    @Test
    void importRulePack_invalidJson_rejected() {
        assertThatThrownBy(() -> service.importRulePack("{invalid"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void importRulePack_happy() {
        String json = "{\"name\":\"导入包\",\"category\":\"PII\",\"sensitivityLevel\":\"high\"}";

        RulePack result = service.importRulePack(json);

        assertThat(result.name()).isEqualTo("导入包");
        verify(repo).save(any(ScanRulePackEntity.class));
    }

    // ---- diff / rollback ----

    @Test
    void diff_happy_returnsChanges() {
        when(repo.findById("rp-1")).thenReturn(Optional.of(pack("rp-1", TENANT, "x", "PII", "draft")));

        var r = service.diff("rp-1", "0.9", "1.0");

        assertThat(r.get("changes")).isInstanceOf(List.class);
        assertThat((List<?>) r.get("changes")).isNotEmpty();
    }

    @Test
    void rollback_happy_setsVersion() {
        ScanRulePackEntity e = pack("rp-1", TENANT, "x", "PII", "draft");
        when(repo.findById("rp-1")).thenReturn(Optional.of(e));

        var r = service.rollback("rp-1", "0.9");

        assertThat(r.get("success")).isEqualTo(true);
        assertThat(r.get("version")).isEqualTo("0.9");
        verify(repo).save(any(ScanRulePackEntity.class));
    }

    // ---- helpers ----

    private ScanRulePackEntity pack(String id, String tenantId, String name, String category, String status) {
        ScanRulePackEntity e = new ScanRulePackEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setName(name);
        e.setCategory(category);
        e.setStatus(status);
        e.setVersion("0.1");
        e.setLogicMode("all");
        e.setHitCount7d(0);
        e.setAccuracy(0.0);
        e.setCreatedAt(Instant.now());
        e.setUpdatedAt(Instant.now());
        return e;
    }
}

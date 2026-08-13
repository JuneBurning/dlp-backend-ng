package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.CreateRulePayload;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.DetectionRule;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.GroupListResult;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.MatchResult;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.RuleException;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.RuleListResponse;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.RuleTestResult;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.RuleVersion;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.TestRulePayload;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.UpdateRulePayload;
import com.dlp.platform.dlp.dlpapi.api.DetectionRuleApi.VersionListResult;
import com.dlp.platform.dlp.dlpapi.repository.DetectionRuleEntity;
import com.dlp.platform.dlp.dlpapi.repository.DetectionRuleJpaRepository;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DetectionRuleService 单元测试。JPA repo mock；PolicyRuleMatcher/ObjectMapper/TenantGuard 真实。
 * 覆盖 list（过滤/分页/统计）、create/update/delete/toggle（校验/越权/happy）、test（keyword/regex/no-match/by-ruleId）、
 * groups/versions/createException（not-found/happy）。
 */
@ExtendWith(MockitoExtension.class)
class DetectionRuleServiceTest {

    private static final String TENANT = "t1";

    @Mock
    private DetectionRuleJpaRepository repo;

    private PolicyRuleMatcher matcher;
    private TenantGuard guard;
    private ObjectMapper objectMapper;
    private DetectionRuleService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req-1"));
        matcher = new PolicyRuleMatcher(new ObjectMapper());
        objectMapper = new ObjectMapper();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new DetectionRuleService(repo, matcher, guard, objectMapper);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private DetectionRuleEntity entity(String id, String tenantId, String name, String type,
                                       boolean enabled, String lifecycle, String severity, String pattern) {
        DetectionRuleEntity e = new DetectionRuleEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setName(name);
        e.setType(type);
        e.setEnabled(enabled);
        e.setLifecycle(lifecycle);
        e.setSeverity(severity);
        e.setPattern(pattern);
        e.setDescription(name + " 描述");
        e.setHitCount(0);
        e.setVersion("1.0");
        e.setUpdatedBy("admin");
        Instant now = Instant.now();
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        return e;
    }

    // ---- list ----

    @Test
    void list_empty_returnsEmpty() {
        when(repo.findByTenantId(TENANT)).thenReturn(List.of());
        RuleListResponse r = service.list(null, null, null, null, null, null, null, 1, 20);
        assertThat(r.items()).isEmpty();
        assertThat(r.total()).isZero();
        assertThat(r.stats().total()).isZero();
    }

    @Test
    void list_happy_returnsItemsAndStats() {
        DetectionRuleEntity e1 = entity("r1", TENANT, "PII rule", "keyword", true, "published", "high", "secret");
        DetectionRuleEntity e2 = entity("r2", TENANT, "fin rule", "regex", false, "testing", "low", "[0-9]");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2));
        RuleListResponse r = service.list(null, null, null, null, null, null, null, 1, 20);
        assertThat(r.items()).hasSize(2);
        assertThat(r.stats().total()).isEqualTo(2);
        assertThat(r.stats().enabled()).isEqualTo(1);
        assertThat(r.stats().keywordCount()).isEqualTo(1);
        assertThat(r.stats().regexCount()).isEqualTo(1);
        assertThat(r.stats().published()).isEqualTo(1);
        assertThat(r.stats().testing()).isEqualTo(1);
    }

    @Test
    void list_filterByType_returnsOnlyMatching() {
        DetectionRuleEntity e1 = entity("r1", TENANT, "PII rule", "keyword", true, "published", "high", "secret");
        DetectionRuleEntity e2 = entity("r2", TENANT, "fin rule", "regex", false, "testing", "low", "[0-9]");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2));
        RuleListResponse r = service.list(null, "keyword", null, null, null, null, null, 1, 20);
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).type()).isEqualTo("keyword");
    }

    @Test
    void list_filterByStatusEnabled_returnsOnlyEnabled() {
        DetectionRuleEntity e1 = entity("r1", TENANT, "PII rule", "keyword", true, "published", "high", "secret");
        DetectionRuleEntity e2 = entity("r2", TENANT, "fin rule", "regex", false, "testing", "low", "[0-9]");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2));
        RuleListResponse r = service.list(null, null, null, "enabled", null, null, null, 1, 20);
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).enabled()).isTrue();
    }

    @Test
    void list_filterByKeyword_matchesNameOrDescription() {
        DetectionRuleEntity e1 = entity("r1", TENANT, "PII rule", "keyword", true, "published", "high", "secret");
        DetectionRuleEntity e2 = entity("r2", TENANT, "fin rule", "regex", false, "testing", "low", "[0-9]");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2));
        RuleListResponse r = service.list("pii", null, null, null, null, null, null, 1, 20);
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).name()).isEqualTo("PII rule");
    }

    @Test
    void list_pagination_splitsAcrossPages() {
        DetectionRuleEntity e1 = entity("r1", TENANT, "a", "keyword", true, "draft", "high", "x");
        DetectionRuleEntity e2 = entity("r2", TENANT, "b", "keyword", true, "draft", "high", "x");
        DetectionRuleEntity e3 = entity("r3", TENANT, "c", "keyword", true, "draft", "high", "x");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2, e3));
        assertThat(service.list(null, null, null, null, null, null, null, 1, 2).items()).hasSize(2);
        assertThat(service.list(null, null, null, null, null, null, null, 2, 2).items()).hasSize(1);
    }

    // ---- create ----

    @Test
    void create_missingName_rejected() {
        assertThatThrownBy(() -> service.create(new CreateRulePayload(
                null, "keyword", null, null, "secret", null, null, null, null, null, null, null)))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
        assertThatThrownBy(() -> service.create(null)).isInstanceOf(ValidationException.class);
    }

    @Test
    void create_happy_savesAndReturnsDto() {
        when(repo.save(any(DetectionRuleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        CreateRulePayload payload = new CreateRulePayload(
                "rule-1", "keyword", "g-pii", "high", "secret", "desc", 0.9,
                null, null, "draft", null, null);
        DetectionRule r = service.create(payload);
        assertThat(r.name()).isEqualTo("rule-1");
        assertThat(r.enabled()).isTrue();
        assertThat(r.lifecycle()).isEqualTo("draft");
        assertThat(r.version()).isEqualTo("1.0");
        assertThat(r.hitCount()).isZero();
        verify(repo).save(any(DetectionRuleEntity.class));
    }

    @Test
    void create_nullLifecycle_defaultsToDraft() {
        when(repo.save(any(DetectionRuleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        CreateRulePayload payload = new CreateRulePayload(
                "rule-2", "regex", null, null, "[0-9]", null, null, null, null, null, null, null);
        DetectionRule r = service.create(payload);
        assertThat(r.lifecycle()).isEqualTo("draft");
    }

    // ---- update ----

    @Test
    void update_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update("missing", new UpdateRulePayload(
                "x", null, null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void update_crossTenant_rejected() {
        DetectionRuleEntity other = entity("r1", "other-tenant", "rule", "keyword", true, "draft", "high", "secret");
        when(repo.findById("r1")).thenReturn(Optional.of(other));
        assertThatThrownBy(() -> service.update("r1", new UpdateRulePayload(
                "x", null, null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void update_happy_savesAndReturnsSuccess() {
        DetectionRuleEntity e = entity("r1", TENANT, "rule", "keyword", true, "draft", "high", "secret");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        when(repo.save(any(DetectionRuleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        Map<String, Object> r = service.update("r1", new UpdateRulePayload(
                "updated", null, null, null, null, null, null, null, null, null, null, null, null));
        assertThat(r.get("success")).isEqualTo(true);
        assertThat(r.get("id")).isEqualTo("r1");
        assertThat(e.getName()).isEqualTo("updated");
        verify(repo).save(e);
    }

    @Test
    void update_enabledFlag_respected() {
        DetectionRuleEntity e = entity("r1", TENANT, "rule", "keyword", true, "draft", "high", "secret");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        when(repo.save(any(DetectionRuleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        service.update("r1", new UpdateRulePayload(
                null, null, null, null, null, null, false, null, null, null, null, null, null));
        assertThat(e.getEnabled()).isFalse();
    }

    // ---- delete / toggle ----

    @Test
    void delete_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void delete_crossTenant_rejected() {
        DetectionRuleEntity other = entity("r1", "other-tenant", "rule", "keyword", true, "draft", "high", "secret");
        when(repo.findById("r1")).thenReturn(Optional.of(other));
        assertThatThrownBy(() -> service.delete("r1")).isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void delete_happy_removes() {
        DetectionRuleEntity e = entity("r1", TENANT, "rule", "keyword", true, "draft", "high", "secret");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        Map<String, Object> r = service.delete("r1");
        assertThat(r.get("success")).isEqualTo(true);
        verify(repo).delete(e);
    }

    @Test
    void toggle_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.toggle("missing", false)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void toggle_happy_setsEnabled() {
        DetectionRuleEntity e = entity("r1", TENANT, "rule", "keyword", true, "draft", "high", "secret");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        when(repo.save(any(DetectionRuleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        Map<String, Object> r = service.toggle("r1", false);
        assertThat(r.get("success")).isEqualTo(true);
        assertThat(r.get("enabled")).isEqualTo(false);
        assertThat(e.getEnabled()).isFalse();
        verify(repo).save(e);
    }

    // ---- test (规则测试) ----

    @Test
    void test_nullPayload_rejected() {
        assertThatThrownBy(() -> service.test(null))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
    }

    @Test
    void test_blankTestText_rejected() {
        assertThatThrownBy(() -> service.test(new TestRulePayload(null, null, null, null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void test_keywordMatch_succeeds() {
        TestRulePayload payload = new TestRulePayload(null, "secret", "keyword", "my secret data");
        RuleTestResult r = service.test(payload);
        assertThat(r.matched()).isTrue();
        assertThat(r.matchCount()).isEqualTo(1);
        assertThat(r.confidence()).isEqualTo(0.9);
        assertThat(r.matches()).extracting(MatchResult::value).contains("secret");
        assertThat(r.triggeredContextRules()).contains("keywords");
    }

    @Test
    void test_regexMatch_succeeds() {
        TestRulePayload payload = new TestRulePayload(null, "[0-9]+", "regex", "abc123");
        RuleTestResult r = service.test(payload);
        assertThat(r.matched()).isTrue();
        assertThat(r.matchCount()).isEqualTo(1);
        assertThat(r.matches().get(0).value()).isEqualTo("123");
        assertThat(r.matches().get(0).detector()).isEqualTo("regex");
    }

    @Test
    void test_noMatch_returnsFalse() {
        TestRulePayload payload = new TestRulePayload(null, "zzz", "keyword", "hello world");
        RuleTestResult r = service.test(payload);
        assertThat(r.matched()).isFalse();
        assertThat(r.matchCount()).isZero();
        assertThat(r.confidence()).isZero();
    }

    @Test
    void test_byRuleId_usesStoredPattern() {
        DetectionRuleEntity e = entity("r1", TENANT, "rule", "keyword", true, "draft", "high", "secret");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        TestRulePayload payload = new TestRulePayload("r1", null, null, "my secret");
        RuleTestResult r = service.test(payload);
        assertThat(r.matched()).isTrue();
        assertThat(r.matches()).extracting(MatchResult::ruleId).contains("r1");
    }

    @Test
    void test_regexInvalidPattern_noMatchNoThrow() {
        TestRulePayload payload = new TestRulePayload(null, "[invalid(", "regex", "anything");
        RuleTestResult r = service.test(payload);
        assertThat(r.matched()).isFalse();
    }

    // ---- groups / versions / createException ----

    @Test
    void groups_returnsCounts() {
        DetectionRuleEntity e1 = entity("r1", TENANT, "a", "keyword", true, "draft", "high", "x");
        e1.setGroupId("g-pii");
        DetectionRuleEntity e2 = entity("r2", TENANT, "b", "keyword", true, "draft", "high", "x");
        e2.setGroupId("g-fin");
        DetectionRuleEntity e3 = entity("r3", TENANT, "c", "keyword", true, "draft", "high", "x");
        e3.setGroupId("g-pii");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2, e3));
        GroupListResult r = service.groups();
        assertThat(r.items()).hasSize(2);
        assertThat(r.total()).isEqualTo(2);
        // g-pii 应有 2 条规则
        assertThat(r.items()).filteredOn(g -> g.id().equals("g-pii"))
                .first().extracting("ruleCount").isEqualTo(2);
    }

    @Test
    void versions_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.versions("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void versions_crossTenant_rejected() {
        DetectionRuleEntity other = entity("r1", "other-tenant", "rule", "keyword", true, "published", "high", "secret");
        when(repo.findById("r1")).thenReturn(Optional.of(other));
        assertThatThrownBy(() -> service.versions("r1")).isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void versions_happy_returnsSeedVersions() {
        DetectionRuleEntity e = entity("r1", TENANT, "rule", "keyword", true, "published", "high", "secret");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        VersionListResult r = service.versions("r1");
        assertThat(r.items()).hasSize(2);
        assertThat(r.total()).isEqualTo(2);
        assertThat(r.items()).extracting(RuleVersion::ruleId).containsOnly("r1");
    }

    @Test
    void createException_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.createException("missing", Map.of()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void createException_happy_returnsException() {
        DetectionRuleEntity e = entity("r1", TENANT, "rule", "keyword", true, "draft", "high", "secret");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        RuleException ex = service.createException("r1", Map.of(
                "pattern", "*.tmp", "reason", "test", "expiresAt", "2026-12-31"));
        assertThat(ex.ruleId()).isEqualTo("r1");
        assertThat(ex.pattern()).isEqualTo("*.tmp");
        assertThat(ex.reason()).isEqualTo("test");
        assertThat(ex.expiresAt()).isEqualTo("2026-12-31");
    }
}

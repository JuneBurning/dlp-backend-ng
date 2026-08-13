package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.repository.BehaviorRuleEntity;
import com.dlp.platform.dlp.dlpapi.repository.BehaviorRuleJpaRepository;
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
 * BehaviorRuleService 单元测试。JPA repo mock；TenantGuard/JsonSupport 真实。
 * 覆盖 list（过滤/分页/统计）、create（校验/默认值）、update/delete/toggle（not-found/越权/happy）。
 */
@ExtendWith(MockitoExtension.class)
class BehaviorRuleServiceTest {

    private static final String TENANT = "t1";

    @Mock
    private BehaviorRuleJpaRepository repo;

    private TenantGuard guard;
    private JsonSupport json;
    private BehaviorRuleService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req-1"));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        json = new JsonSupport(new ObjectMapper());
        service = new BehaviorRuleService(repo, guard, json);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private BehaviorRuleEntity entity(String id, String tenantId, String name,
                                      boolean enabled, String publishStatus,
                                      String channel, String severity) {
        BehaviorRuleEntity e = new BehaviorRuleEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setName(name);
        e.setEnabled(enabled);
        e.setPublishStatus(publishStatus);
        e.setChannel(channel);
        e.setSeverity(severity);
        e.setHitCount(0);
        Instant now = Instant.now();
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        e.setRuleJson(json.toJson(Map.of("name", name, "channel", channel)));
        return e;
    }

    // ---- list ----

    @Test
    void list_empty_returnsEmpty() {
        when(repo.findByTenantId(TENANT)).thenReturn(List.of());
        Map<String, Object> r = service.list(null, null, null, 1, 20);
        assertThat((List<?>) r.get("items")).isEmpty();
        assertThat(r.get("total")).isEqualTo(0L);
        assertThat(r.get("page")).isEqualTo(1);
    }

    @Test
    void list_happy_returnsItems() {
        BehaviorRuleEntity e1 = entity("r1", TENANT, "rule-1", true, "published", "email", "high");
        BehaviorRuleEntity e2 = entity("r2", TENANT, "rule-2", false, "draft", "im", "low");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2));
        Map<String, Object> r = service.list(null, null, null, 1, 20);
        assertThat((List<?>) r.get("items")).hasSize(2);
        assertThat(r.get("total")).isEqualTo(2L);
    }

    @Test
    void list_filterByChannel_returnsOnlyMatching() {
        BehaviorRuleEntity e1 = entity("r1", TENANT, "rule-1", true, "published", "email", "high");
        BehaviorRuleEntity e2 = entity("r2", TENANT, "rule-2", false, "draft", "im", "low");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2));
        Map<String, Object> r = service.list(null, "email", null, 1, 20);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) r.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("channel")).isEqualTo("email");
    }

    @Test
    void list_filterByStatusEnabled_returnsOnlyEnabled() {
        BehaviorRuleEntity e1 = entity("r1", TENANT, "rule-1", true, "published", "email", "high");
        BehaviorRuleEntity e2 = entity("r2", TENANT, "rule-2", false, "draft", "im", "low");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2));
        Map<String, Object> r = service.list(null, null, "enabled", 1, 20);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) r.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id")).isEqualTo("r1");
    }

    @Test
    void list_filterByKeyword_matchesName() {
        BehaviorRuleEntity e1 = entity("r1", TENANT, "PII detector", true, "published", "email", "high");
        BehaviorRuleEntity e2 = entity("r2", TENANT, "finance rule", false, "draft", "im", "low");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2));
        Map<String, Object> r = service.list("pii", null, null, 1, 20);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) r.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("name")).isEqualTo("PII detector");
    }

    @Test
    void list_stats_countsEnabledPublished() {
        BehaviorRuleEntity e1 = entity("r1", TENANT, "rule-1", true, "published", "email", "high");
        BehaviorRuleEntity e2 = entity("r2", TENANT, "rule-2", false, "draft", "im", "low");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2));
        Map<String, Object> r = service.list(null, null, null, 1, 20);
        @SuppressWarnings("unchecked")
        Map<String, Object> stats = (Map<String, Object>) r.get("stats");
        assertThat(stats.get("total")).isEqualTo(2L);
        assertThat(stats.get("enabled")).isEqualTo(1L);
        assertThat(stats.get("published")).isEqualTo(1L);
        assertThat(stats.get("draft")).isEqualTo(1L);
        assertThat(stats.get("highSeverity")).isEqualTo(1L);
    }

    @Test
    void list_pagination_splitsAcrossPages() {
        BehaviorRuleEntity e1 = entity("r1", TENANT, "rule-1", true, "draft", "email", "high");
        BehaviorRuleEntity e2 = entity("r2", TENANT, "rule-2", true, "draft", "im", "low");
        BehaviorRuleEntity e3 = entity("r3", TENANT, "rule-3", true, "draft", "network", "medium");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2, e3));
        Map<String, Object> p1 = service.list(null, null, null, 1, 2);
        assertThat((List<?>) p1.get("items")).hasSize(2);
        Map<String, Object> p2 = service.list(null, null, null, 2, 2);
        assertThat((List<?>) p2.get("items")).hasSize(1);
    }

    // ---- create ----

    @Test
    void create_missingName_rejected() {
        assertThatThrownBy(() -> service.create(Map.of()))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
        assertThatThrownBy(() -> service.create(null))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void create_happy_savesAndReturnsDto() {
        when(repo.save(any(BehaviorRuleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        Map<String, Object> r = service.create(Map.of(
                "name", "new-rule", "channel", "email", "severity", "high"));
        assertThat(r.get("name")).isEqualTo("new-rule");
        assertThat(r.get("enabled")).isEqualTo(true);   // 默认 enabled
        assertThat(r.get("publishStatus")).isEqualTo("draft");  // 默认 draft
        assertThat(r.get("hitCount")).isEqualTo(0);
        assertThat(r.get("id")).isNotNull();
        verify(repo).save(any(BehaviorRuleEntity.class));
    }

    @Test
    void create_explicitEnabledFalse_respected() {
        when(repo.save(any(BehaviorRuleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        Map<String, Object> r = service.create(Map.of(
                "name", "disabled-rule", "enabled", false, "publishStatus", "published"));
        assertThat(r.get("enabled")).isEqualTo(false);
        assertThat(r.get("publishStatus")).isEqualTo("published");
    }

    // ---- update ----

    @Test
    void update_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update("missing", Map.of("name", "x")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void update_crossTenant_rejected() {
        BehaviorRuleEntity other = entity("r1", "other-tenant", "rule", true, "draft", "email", "high");
        when(repo.findById("r1")).thenReturn(Optional.of(other));
        assertThatThrownBy(() -> service.update("r1", Map.of("name", "x")))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void update_happy_mergesAndSaves() {
        BehaviorRuleEntity e = entity("r1", TENANT, "rule", true, "draft", "email", "high");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        when(repo.save(any(BehaviorRuleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        Map<String, Object> r = service.update("r1", Map.of(
                "name", "updated", "designerConfig", Map.of("x", 1)));
        assertThat(r.get("success")).isEqualTo(true);
        assertThat(r.get("id")).isEqualTo("r1");
        verify(repo).save(e);
    }

    @Test
    void update_togglesEnabledViaPayload() {
        BehaviorRuleEntity e = entity("r1", TENANT, "rule", true, "draft", "email", "high");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        when(repo.save(any(BehaviorRuleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        Map<String, Object> r = service.update("r1", Map.of("enabled", false));
        assertThat(r.get("success")).isEqualTo(true);
        assertThat(e.getEnabled()).isFalse();
    }

    // ---- delete ----

    @Test
    void delete_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete("missing"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void delete_crossTenant_rejected() {
        BehaviorRuleEntity other = entity("r1", "other-tenant", "rule", true, "draft", "email", "high");
        when(repo.findById("r1")).thenReturn(Optional.of(other));
        assertThatThrownBy(() -> service.delete("r1"))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void delete_happy_removes() {
        BehaviorRuleEntity e = entity("r1", TENANT, "rule", true, "draft", "email", "high");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        Map<String, Object> r = service.delete("r1");
        assertThat(r.get("success")).isEqualTo(true);
        verify(repo).delete(e);
    }

    // ---- toggle ----

    @Test
    void toggle_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.toggle("missing", false))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void toggle_happy_setsEnabled() {
        BehaviorRuleEntity e = entity("r1", TENANT, "rule", true, "draft", "email", "high");
        when(repo.findById("r1")).thenReturn(Optional.of(e));
        when(repo.save(any(BehaviorRuleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        Map<String, Object> r = service.toggle("r1", false);
        assertThat(r.get("enabled")).isEqualTo(false);
        assertThat(r.get("success")).isEqualTo(true);
        assertThat(e.getEnabled()).isFalse();
        verify(repo).save(e);
    }
}

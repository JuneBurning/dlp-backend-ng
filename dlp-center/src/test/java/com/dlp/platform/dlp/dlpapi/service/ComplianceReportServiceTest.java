package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.GenerateReportParams;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.ListResult;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.ReportJob;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.ReportSubscription;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.ReportTemplate;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.SlaFunnelStage;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.SlaStats;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.SubscriptionCreateParams;
import com.dlp.platform.dlp.dlpapi.repository.AlertJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.ReportSubscriptionEntity;
import com.dlp.platform.dlp.dlpapi.repository.ReportSubscriptionJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * {@link ComplianceReportService} 单元测试：mock JPA 仓储；真实 InMemoryObjectStore + TenantGuard。
 */
@ExtendWith(MockitoExtension.class)
class ComplianceReportServiceTest {

    private static final String TENANT = "t-acme";

    @Mock
    private ReportSubscriptionJpaRepository subRepo;
    @Mock
    private TimeSeriesStore timeSeriesStore;
    @Mock
    private AlertJpaRepository alertRepo;

    private ObjectStore objectStore;
    private TenantGuard guard;
    private ComplianceReportService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        objectStore = new InMemoryObjectStore();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new ComplianceReportService(subRepo, timeSeriesStore, objectStore, guard,
                new ObjectMapper(), alertRepo);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    // ---- templates ----

    @Test
    void templates_noCategory_returnsAll() {
        ListResult<ReportTemplate> r = service.templates(null);
        assertThat(r.total()).isEqualTo(6);
        assertThat(r.items()).hasSize(6);
    }

    @Test
    void templates_allKeyword_returnsAll() {
        assertThat(service.templates("all").total()).isEqualTo(6);
    }

    @Test
    void templates_specificCategory_filters() {
        ListResult<ReportTemplate> r = service.templates("compliance");
        assertThat(r.items()).allSatisfy(t -> assertThat(t.category()).isEqualTo("compliance"));
        assertThat(r.total()).isEqualTo(2); // 财务数据保护月报 + PII 合规周报
    }

    @Test
    void templates_unknownCategory_empty() {
        ListResult<ReportTemplate> r = service.templates("nope");
        assertThat(r.items()).isEmpty();
        assertThat(r.total()).isZero();
    }

    // ---- generate / getJobStatus ----

    @Test
    void generate_nullParams_rejected() {
        assertThatThrownBy(() -> service.generate(null))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
    }

    @Test
    void generate_nullTemplateId_rejected() {
        assertThatThrownBy(() -> service.generate(new GenerateReportParams(null, "PDF", null, null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void generate_happy_persistsJobAndObject() {
        Map<String, Object> r = service.generate(new GenerateReportParams("tpl-1", "PDF", null, null));
        String jobId = (String) r.get("jobId");
        assertThat(jobId).startsWith("job-");
        ReportJob job = service.getJobStatus(jobId);
        assertThat(job.status()).isEqualTo("completed");
        assertThat(job.templateId()).isEqualTo("tpl-1");
        assertThat(job.format()).isEqualTo("PDF");
        assertThat(job.downloadUrl()).isNotBlank();
        assertThat(objectStore.exists(job.downloadUrl())).isTrue();
    }

    @Test
    void generate_nullFormat_defaultsPdf() {
        Map<String, Object> r = service.generate(new GenerateReportParams("tpl-2", null, null, null));
        ReportJob job = service.getJobStatus((String) r.get("jobId"));
        assertThat(job.format()).isEqualTo("PDF");
    }

    @Test
    void getJobStatus_unknown_throwsNotFound() {
        assertThatThrownBy(() -> service.getJobStatus("missing"))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("missing");
    }

    // ---- history ----

    @Test
    void history_default_returnsAllPaginated() {
        ListResult<Map<String, Object>> r = service.history(null, null, null);
        assertThat(r.total()).isEqualTo(8);
        // 默认 pageSize = max(1, total) → 全量
        assertThat(r.items()).hasSize(8);
    }

    @Test
    void history_pagination_respectsPageAndSize() {
        ListResult<Map<String, Object>> p1 = service.history(1, 3, null);
        assertThat(p1.items()).hasSize(3);
        assertThat(p1.total()).isEqualTo(8);
        ListResult<Map<String, Object>> p2 = service.history(3, 3, null);
        assertThat(p2.items()).hasSize(2); // 第三页只剩 2 条
        // 不同页内容不同
        assertThat(p1.items().get(0).get("id")).isNotEqualTo(p2.items().get(0).get("id"));
    }

    @Test
    void history_categoryFilter_applies() {
        ListResult<Map<String, Object>> r = service.history(null, null, "compliance");
        assertThat(r.items()).allSatisfy(h -> assertThat(h.get("category")).isEqualTo("compliance"));
        assertThat(r.total()).isGreaterThan(0);
    }

    // ---- subscriptions ----

    @Test
    void subscriptions_returnsTenantOwned() {
        ReportSubscriptionEntity e = newEntity("s1", TENANT, "tpl-1");
        when(subRepo.findByTenantId(TENANT)).thenReturn(List.of(e));
        ListResult<ReportSubscription> r = service.subscriptions();
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).id()).isEqualTo("s1");
        assertThat(r.items().get(0).recipients()).containsExactly("a@corp", "b@corp");
    }

    @Test
    void createSubscription_happy_persistsAndReturnsDto() {
        when(subRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        ReportSubscription s = service.createSubscription(
                new SubscriptionCreateParams("tpl-2", "0 0 * * 1", "每周", List.of("x@corp"), "PDF", true));
        assertThat(s.templateId()).isEqualTo("tpl-2");
        assertThat(s.cron()).isEqualTo("0 0 * * 1");
        assertThat(s.recipients()).containsExactly("x@corp");
        assertThat(s.format()).isEqualTo("PDF");
        assertThat(s.enabled()).isTrue();
    }

    @Test
    void createSubscription_nullTemplateId_rejected() {
        assertThatThrownBy(() -> service.createSubscription(
                new SubscriptionCreateParams(null, null, null, null, null, null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void createSubscription_nullFormat_defaultsPdf() {
        when(subRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        ReportSubscription s = service.createSubscription(
                new SubscriptionCreateParams("tpl-1", null, null, null, null, null));
        assertThat(s.format()).isEqualTo("PDF");
        assertThat(s.enabled()).isTrue(); // null enabled → true
    }

    @Test
    void updateSubscription_nullParams_rejected() {
        ReportSubscriptionEntity e = newEntity("s1", TENANT, "tpl-1");
        when(subRepo.findById("s1")).thenReturn(Optional.of(e));
        assertThatThrownBy(() -> service.updateSubscription("s1", null))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void updateSubscription_crossTenant_denied() {
        ReportSubscriptionEntity e = newEntity("s1", "other-tenant", "tpl-1");
        when(subRepo.findById("s1")).thenReturn(Optional.of(e));
        assertThatThrownBy(() -> service.updateSubscription("s1",
                new SubscriptionCreateParams("tpl-1", null, null, null, null, null)))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void updateSubscription_partialUpdate_appliesAndSaves() {
        ReportSubscriptionEntity e = newEntity("s1", TENANT, "tpl-1");
        when(subRepo.findById("s1")).thenReturn(Optional.of(e));
        when(subRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        Map<String, Object> r = service.updateSubscription("s1",
                new SubscriptionCreateParams(null, "0 0 1 * *", null, List.of("z@corp"), "XLSX", false));
        assertThat(r).containsEntry("success", true).containsEntry("id", "s1");
        assertThat(e.getCron()).isEqualTo("0 0 1 * *");
        assertThat(e.getFormat()).isEqualTo("XLSX");
        assertThat(e.getEnabled()).isFalse();
        assertThat(e.getRecipients()).contains("z@corp");
    }

    @Test
    void deleteSubscription_unknown_throwsNotFound() {
        when(subRepo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteSubscription("missing"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void deleteSubscription_crossTenant_denied() {
        ReportSubscriptionEntity e = newEntity("s1", "other-tenant", "tpl-1");
        when(subRepo.findById("s1")).thenReturn(Optional.of(e));
        assertThatThrownBy(() -> service.deleteSubscription("s1"))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void deleteSubscription_happy_removes() {
        ReportSubscriptionEntity e = newEntity("s1", TENANT, "tpl-1");
        when(subRepo.findById("s1")).thenReturn(Optional.of(e));
        Map<String, Object> r = service.deleteSubscription("s1");
        assertThat(r).containsEntry("success", true);
    }

    // ---- slaStats ----

    @Test
    void slaStats_happy_usesRealAlertCounts() {
        when(alertRepo.countByTenantId(TENANT)).thenReturn(100L);
        when(alertRepo.countByTenantIdAndStatus(TENANT, "closed")).thenReturn(40L);
        SlaStats stats = service.slaStats();
        // summary.totalAlerts / closedAlerts 来自真实计数
        assertThat(stats.summary().totalAlerts()).isEqualTo(100L);
        assertThat(stats.summary().closedAlerts()).isEqualTo(40L);
        assertThat(stats.summary().disposalRate()).isEqualTo(40.0);
        // 漏斗：检测基数 = totalAlerts
        SlaFunnelStage detected = stats.funnel().get(0);
        assertThat(detected.stage()).isEqualTo("检测");
        assertThat(detected.count()).isEqualTo(100L);
        // 处置阶段 = closedAlerts
        SlaFunnelStage handled = stats.funnel().get(3);
        assertThat(handled.count()).isEqualTo(40L);
        assertThat(handled.percentage()).isEqualTo(40.0);
        assertThat(stats.top10Policies()).hasSize(4);
        assertThat(stats.trend()).hasSize(7);
    }

    @Test
    void slaStats_zeroAlerts_avoidsDivideByZero() {
        when(alertRepo.countByTenantId(TENANT)).thenReturn(0L);
        when(alertRepo.countByTenantIdAndStatus(TENANT, "closed")).thenReturn(0L);
        SlaStats stats = service.slaStats();
        assertThat(stats.summary().totalAlerts()).isZero();
        assertThat(stats.summary().disposalRate()).isZero();
        // 漏斗分母为 0 时百分比为 0
        assertThat(stats.funnel().get(1).percentage()).isZero();
    }

    // ---- externalSubmission ----

    @Test
    void externalSubmission_putGetRoundTrip() {
        Map<String, Object> r = service.externalSubmission();
        assertThat(r).containsEntry("bootstrapReady", true);
        String ref = (String) r.get("submissionPackageRef");
        assertThat(ref).isNotBlank();
        assertThat(objectStore.exists(ref)).isTrue();
        assertThat(r.get("packageSize")).isEqualTo(((byte[]) objectStore.get(ref)).length);
        @SuppressWarnings("unchecked")
        List<Object> templates = (List<Object>) r.get("templates");
        assertThat(templates).containsExactly("tpl-1", "tpl-3", "tpl-4");
    }

    // ---- helpers ----

    private ReportSubscriptionEntity newEntity(String id, String tenantId, String templateId) {
        ReportSubscriptionEntity e = new ReportSubscriptionEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setTemplateId(templateId);
        e.setTemplateName("模板 " + templateId);
        e.setCron("0 0 * * *");
        e.setCronLabel("每日");
        e.setRecipients("[\"a@corp\",\"b@corp\"]");
        e.setFormat("PDF");
        e.setEnabled(true);
        e.setCreatedAt(java.time.Instant.now());
        return e;
    }
}

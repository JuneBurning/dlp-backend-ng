package com.dlp.platform.compliance.report.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.compliance.report.api.ReportApi;
import com.dlp.platform.compliance.report.repository.ReportTemplateEntity;
import com.dlp.platform.compliance.report.repository.ReportTemplateJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link ReportService} H2 切片测试（design.md §3.11 报表模板/调度 PG）。
 * 验证模板列表/生成（job+history+对象存储）/任务状态/历史/订阅 CRUD + 租户隔离。
 */
@DataJpaTest
@Import({ReportService.class, ReportRenderer.class, ReportSubscriptionScheduler.class,
        ReportGenerationWorker.class, ReportServiceTest.TestBeans.class})
@TestPropertySource(properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "dlp.reports.scheduling-enabled=false"})
class ReportServiceTest {

    private static final String TENANT = "t1";

    @Autowired
    private ReportService service;
    @Autowired
    private ReportTemplateJpaRepository templates;
    @Autowired
    private ObjectStore objectStore;
    @Autowired
    private ReportSubscriptionScheduler scheduler;
    @Autowired
    private ReportGenerationWorker worker;

    @TestConfiguration
    static class TestBeans {
        @Bean
        ObjectStore objectStore() { return new InMemoryObjectStore(); }
        @Bean
        TenantGuard tenantGuard() { return new TenantGuard(new InMemorySecurityAuditAlerter()); }
        @Bean
        ObjectMapper objectMapper() { return new ObjectMapper(); }
    }

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        seedTemplate("tpl-1", "GDPR 审计报告", "compliance",
                List.of("GDPR Art.30"), List.of("PDF", "DOCX"), 42);
        seedTemplate("tpl-2", "运营月报", "operational",
                List.of(), List.of("XLSX"), 20);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private void seedTemplate(String id, String name, String category,
                              List<String> regs, List<String> formats, int pages) {
        ReportTemplateEntity e = new ReportTemplateEntity();
        e.setId(id);
        e.setTenantId(TENANT);
        e.setName(name);
        e.setDescription(name);
        e.setCategory(category);
        try {
            ObjectMapper m = new ObjectMapper();
            e.setApplicableRegulations(m.writeValueAsString(regs));
            e.setFormats(m.writeValueAsString(formats));
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
        e.setEstimatedPages(pages);
        e.setCreatedAt(Instant.now());
        e.setUpdatedAt(Instant.now());
        templates.save(e);
    }

    @Test
    void listTemplates_allReturned() {
        var all = service.listTemplates(null);
        assertThat(all).hasSize(2);
        var tpl1 = all.stream().filter(t -> t.id().equals("tpl-1")).findFirst().orElseThrow();
        assertThat(tpl1.category()).isEqualTo("compliance");
        assertThat(tpl1.format()).containsExactly("PDF", "DOCX");
        assertThat(tpl1.applicableRegulations()).containsExactly("GDPR Art.30");
        assertThat(tpl1.estimatedPages()).isEqualTo(42);
    }

    @Test
    void listTemplates_filterByCategory() {
        assertThat(service.listTemplates("compliance")).hasSize(1);
        assertThat(service.listTemplates("operational")).hasSize(1);
        assertThat(service.listTemplates("audit")).isEmpty();
    }

    @Test
    void generate_isAsync_thenWorkerCompletes() {
        String jobId = service.generate(new ReportApi.GenerateReportRequest(
                "tpl-1", "PDF", null, null));
        assertThat(jobId).startsWith("rj-");

        // 异步：generate 仅建 pending 任务
        ReportApi.ReportJob pending = service.getJobStatus(jobId);
        assertThat(pending.status()).isEqualTo("pending");
        assertThat(pending.progress()).isZero();

        // worker 处理 → completed
        service.processJob(jobId);
        ReportApi.ReportJob job = service.getJobStatus(jobId);
        assertThat(job.status()).isEqualTo("completed");
        assertThat(job.progress()).isEqualTo(100);
        assertThat(job.format()).isEqualTo("PDF");
        assertThat(job.downloadUrl()).isNotBlank();
        assertThat(objectStore.exists(job.downloadUrl())).isTrue();

        // 历史已记录
        var hist = (java.util.List<?>) service.listHistory(1, 20, null).get("items");
        assertThat(hist).hasSize(1);
    }

    @Test
    void processJob_idempotentOnCompleted() {
        String jobId = service.generate(new ReportApi.GenerateReportRequest("tpl-1", "PDF", null, null));
        service.processJob(jobId);
        // 二次处理不重复执行
        service.processJob(jobId);
        var hist = (java.util.List<?>) service.listHistory(1, 20, null).get("items");
        assertThat(hist).hasSize(1);
    }

    @Test
    void generate_templateNotFound_rejected() {
        assertThatThrownBy(() -> service.generate(new ReportApi.GenerateReportRequest(
                "missing", "PDF", null, null))).isInstanceOf(com.dlp.platform.common.exception.NotFoundException.class);
    }

    @Test
    void generate_missingParams_rejected() {
        assertThatThrownBy(() -> service.generate(new ReportApi.GenerateReportRequest(null, "PDF", null, null)))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
    }

    @Test
    void getJobStatus_notFound_rejected() {
        assertThatThrownBy(() -> service.getJobStatus("no-such-job"))
                .isInstanceOf(com.dlp.platform.common.exception.NotFoundException.class);
    }

    @Test
    void history_paginationAndCategoryFilter() {
        String j1 = service.generate(new ReportApi.GenerateReportRequest("tpl-1", "PDF", null, null));
        String j2 = service.generate(new ReportApi.GenerateReportRequest("tpl-2", "XLSX", null, null));
        service.processJob(j1);
        service.processJob(j2);
        var all = service.listHistory(1, 50, null);
        assertThat((long) all.get("total")).isEqualTo(2);
        var ops = service.listHistory(1, 50, "operational");
        assertThat((long) ops.get("total")).isEqualTo(1);
    }

    @Test
    void subscriptions_crudRoundTrip() {
        var created = service.createSubscription(new ReportApi.SubscriptionRequest(
                "tpl-1", "0 0 8 * * *", "每日 08:00", List.of("compliance@x.com", "ciso@x.com"),
                "PDF", true));
        assertThat(created.id()).isNotBlank();
        assertThat(created.templateName()).isEqualTo("GDPR 审计报告");
        assertThat(created.recipients()).containsExactly("compliance@x.com", "ciso@x.com");
        assertThat(created.enabled()).isTrue();

        // 更新（禁用）
        var upd = service.updateSubscription(created.id(),
                new ReportApi.SubscriptionRequest(null, null, null, null, null, false));
        assertThat(upd.get("success")).isEqualTo(true);
        var list = service.listSubscriptions();
        assertThat(list).hasSize(1);
        assertThat(list.get(0).enabled()).isFalse();

        // 删除
        service.deleteSubscription(created.id());
        assertThat(service.listSubscriptions()).isEmpty();
    }

    @Test
    void createSubscription_validation() {
        assertThatThrownBy(() -> service.createSubscription(new ReportApi.SubscriptionRequest(
                "tpl-1", "", null, List.of("a@x.com"), "PDF", true)))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
        assertThatThrownBy(() -> service.createSubscription(new ReportApi.SubscriptionRequest(
                "tpl-1", "0 0 8 * * *", null, List.of(), "PDF", true)))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
    }

    @Test
    void subscriptionScheduler_triggersGenerateOnDue() {
        var sub = service.createSubscription(new ReportApi.SubscriptionRequest(
                "tpl-1", "0 0 8 * * *", "每日 08:00", List.of("ciso@x.com"), "PDF", true));
        // 新建订阅 next_send_at=null → 到期
        scheduler.scanDueSubscriptions();  // 注意：调度器会 clear 租户上下文

        // 订阅已更新：last_sent_at 设值、next_send_at 在未来
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        var updated = service.listSubscriptions().get(0);
        assertThat(updated.lastSentAt()).isNotNull();
        assertThat(updated.nextSendAt()).isNotNull();
        assertThat(java.time.Instant.parse(updated.nextSendAt())).isAfter(java.time.Instant.now().minusSeconds(1));

        // 调度器创建了 pending 任务（worker 处理前，无 history）
        var hist = service.listHistory(1, 50, null);
        assertThat((long) hist.get("total")).isZero();
    }

    @Test
    void worker_processesPendingJobsFromScheduler() {
        service.createSubscription(new ReportApi.SubscriptionRequest(
                "tpl-1", "0 0 8 * * *", "每日 08:00", List.of("ciso@x.com"), "PDF", true));
        scheduler.scanDueSubscriptions();      // 调度器建 pending job
        worker.processPendingJobs();           // worker 处理 → completed + history

        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        var hist = service.listHistory(1, 50, null);
        assertThat((long) hist.get("total")).isEqualTo(1); // 全异步管道：scheduler→worker→history
    }
}

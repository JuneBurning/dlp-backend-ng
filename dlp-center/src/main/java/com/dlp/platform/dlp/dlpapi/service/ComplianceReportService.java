package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.GenerateReportParams;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.ListResult;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.ReportJob;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.ReportSubscription;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.ReportTemplate;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.SlaFunnelStage;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.SlaStats;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.SlaSummary;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.SlaTop10Policy;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.SlaTrendPoint;
import com.dlp.platform.dlp.dlpapi.api.ComplianceReportApi.SubscriptionCreateParams;
import com.dlp.platform.dlp.dlpapi.repository.AlertJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.ReportSubscriptionEntity;
import com.dlp.platform.dlp.dlpapi.repository.ReportSubscriptionJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DLP 合规报表服务（对接 /dlp/reports*）。
 * SLA 聚合 = TimeSeriesStore（ClickHouse，design.md §3.11）；报表导出 = ObjectStore（MinIO）；订阅 = JPA（PostgreSQL）。
 */
@Service
public class ComplianceReportService {

    private static final String SERIES_SLA = "sla-metrics";

    private final ReportSubscriptionJpaRepository subRepo;
    private final TimeSeriesStore timeSeriesStore;
    private final ObjectStore objectStore;
    private final TenantGuard guard;
    private final ObjectMapper objectMapper;
    private final AlertJpaRepository alertRepo;

    private final Map<String, ReportJob> jobs = new ConcurrentHashMap<>();

    public ComplianceReportService(ReportSubscriptionJpaRepository subRepo, TimeSeriesStore timeSeriesStore,
                                    ObjectStore objectStore, TenantGuard guard, ObjectMapper objectMapper,
                                    AlertJpaRepository alertRepo) {
        this.subRepo = subRepo;
        this.timeSeriesStore = timeSeriesStore;
        this.objectStore = objectStore;
        this.guard = guard;
        this.objectMapper = objectMapper;
        this.alertRepo = alertRepo;
    }

    public ListResult<ReportTemplate> templates(String category) {
        List<ReportTemplate> all = List.of(
                tpl("tpl-1", "财务数据保护月报", "compliance", List.of("等保2.0", "GDPR"), List.of("PDF", "XLSX"), 24),
                tpl("tpl-2", "源代码防泄露周报", "operational", List.of("企业自研策略"), List.of("PDF", "DOCX"), 12),
                tpl("tpl-3", "PII 合规周报", "compliance", List.of("PIPL", "GDPR"), List.of("XLSX", "PDF"), 18),
                tpl("tpl-4", "安全运营月报", "executive", List.of("ISO27001"), List.of("PDF", "HTML"), 30),
                tpl("tpl-5", "审计日志导出", "audit", List.of("等保2.0"), List.of("CSV", "XLSX"), 50),
                tpl("tpl-6", "AI 安全季度报告", "operational", List.of("企业AI策略"), List.of("PDF"), 20)
        );
        List<ReportTemplate> filtered = all.stream()
                .filter(t -> category == null || category.isBlank() || "all".equalsIgnoreCase(category)
                        || category.equalsIgnoreCase(t.category()))
                .toList();
        return new ListResult<>(filtered, filtered.size());
    }

    public Map<String, Object> generate(GenerateReportParams params) {
        if (params == null || params.templateId() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "templateId 不能为空");
        }
        String tenantId = guard.currentTenantId();
        String jobId = "job-" + UUID.randomUUID();
        // 对象存储：生成报表文件（demo：写入占位内容；生产由报表引擎渲染）
        String ref = objectStore.put(tenantId, "reports/" + jobId + "." + (params.format() == null ? "pdf" : params.format().toLowerCase()),
                ("报表内容 " + params.templateId()).getBytes(StandardCharsets.UTF_8));
        ReportJob job = new ReportJob(jobId, "completed", 100, Instant.now().toString(),
                params.templateId(), params.format() == null ? "PDF" : params.format(), ref);
        jobs.put(jobId, job);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("jobId", jobId);
        return r;
    }

    public ReportJob getJobStatus(String jobId) {
        ReportJob j = jobs.get(jobId);
        if (j == null) {
            throw new NotFoundException("报表任务不存在：" + jobId);
        }
        return j;
    }

    public ListResult<Map<String, Object>> history(Integer page, Integer pageSize, String category) {
        List<Map<String, Object>> all = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            Map<String, Object> h = new LinkedHashMap<>();
            h.put("id", "hist-" + i);
            h.put("templateId", "tpl-" + ((i % 6) + 1));
            h.put("templateName", "模板 " + i);
            h.put("name", "报表-" + i);
            h.put("generatedAt", "2026-03-" + String.format("%02d", i) + "T08:00:00Z");
            h.put("generatedBy", "admin");
            h.put("size", (i * 128) + "KB");
            h.put("format", i % 2 == 0 ? "XLSX" : "PDF");
            h.put("status", "completed");
            h.put("downloadUrl", "reports/hist-" + i);
            h.put("category", List.of("compliance", "operational", "executive", "audit").get(i % 4));
            all.add(h);
        }
        List<Map<String, Object>> filtered = all.stream()
                .filter(h -> category == null || category.isBlank() || "all".equalsIgnoreCase(category)
                        || category.equalsIgnoreCase(String.valueOf(h.get("category"))))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Map<String, Object>> items = filtered.stream().skip((long) (p - 1) * s).limit(s).toList();
        return new ListResult<>(items, total);
    }

    public ListResult<ReportSubscription> subscriptions() {
        String tenantId = guard.currentTenantId();
        List<ReportSubscription> items = subRepo.findByTenantId(tenantId).stream().map(this::toDto).toList();
        return new ListResult<>(items, items.size());
    }

    public ReportSubscription createSubscription(SubscriptionCreateParams params) {
        if (params == null || params.templateId() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "templateId 不能为空");
        }
        ReportSubscriptionEntity e = new ReportSubscriptionEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        e.setTemplateId(params.templateId());
        e.setTemplateName("模板 " + params.templateId());
        e.setCron(params.cron());
        e.setCronLabel(params.cronLabel());
        e.setRecipients(toJson(params.recipients()));
        e.setFormat(params.format() == null ? "PDF" : params.format());
        e.setEnabled(params.enabled() == null || params.enabled());
        Instant now = Instant.now();
        e.setCreatedAt(now);
        e.setNextSendAt(now);
        subRepo.save(e);
        return toDto(e);
    }

    public Map<String, Object> updateSubscription(String id, SubscriptionCreateParams params) {
        ReportSubscriptionEntity e = requireOwned(id);
        if (params == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "参数不能为空");
        }
        if (params.cron() != null) e.setCron(params.cron());
        if (params.cronLabel() != null) e.setCronLabel(params.cronLabel());
        if (params.recipients() != null) e.setRecipients(toJson(params.recipients()));
        if (params.format() != null) e.setFormat(params.format());
        if (params.enabled() != null) e.setEnabled(params.enabled());
        subRepo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("id", id);
        return r;
    }

    public Map<String, Object> deleteSubscription(String id) {
        ReportSubscriptionEntity e = requireOwned(id);
        subRepo.delete(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    public SlaStats slaStats() {
        String tenantId = guard.currentTenantId();
        // summary 真实计数：从 dlp_alerts 计 total/closed/disposalRate（mttd/mtta/mttr 趋势/漏斗/Top10 仍 seeded）
        long totalAlerts = alertRepo.countByTenantId(tenantId);
        long closedAlerts = alertRepo.countByTenantIdAndStatus(tenantId, "closed");
        double disposalRate = totalAlerts == 0 ? 0 : 100.0 * closedAlerts / totalAlerts;
        double mttd = 8.5, mtta = 15.2, mttr = 42.0;

        List<SlaTrendPoint> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            trend.add(new SlaTrendPoint("2026-03-" + String.format("%02d", 10 + i),
                    7 + i * 0.5, 12 + i * 0.8, 38 + i * 1.2));
        }
        // 漏斗：以真实 totalAlerts 为基数，按真实处置比例派生（closed 用真实计数）
        long detected = totalAlerts;
        long assigned = (long) (totalAlerts * 0.76);
        long investigated = (long) (totalAlerts * 0.48);
        long handled = closedAlerts;
        List<SlaFunnelStage> funnel = List.of(
                new SlaFunnelStage("检测", detected, 100.0),
                new SlaFunnelStage("分派", assigned, totalAlerts == 0 ? 0 : 100.0 * assigned / totalAlerts),
                new SlaFunnelStage("调查", investigated, totalAlerts == 0 ? 0 : 100.0 * investigated / totalAlerts),
                new SlaFunnelStage("处置", handled, disposalRate));
        List<SlaTop10Policy> top = List.of(
                new SlaTop10Policy(1, "AI模型输入审计", 12847, 1820, 14.2),
                new SlaTop10Policy(2, "文件行为审计", 12847, 980, 7.6),
                new SlaTop10Policy(3, "网络行为审计", 8934, 720, 8.1),
                new SlaTop10Policy(4, "个人信息保护", 1284, 210, 16.4));
        SlaSummary summary = new SlaSummary(mttd, mtta, mttr, disposalRate, 5.6, totalAlerts, closedAlerts);
        return new SlaStats(trend, funnel, top, summary);
    }

    public Map<String, Object> externalSubmission() {
        String tenantId = guard.currentTenantId();
        // 对象存储：外部报送包（put→ref→get 往返）
        String pkg = "{\"type\":\"external-submission\",\"templates\":6,\"regulations\":[\"GDPR\",\"PIPL\"]}";
        String ref = objectStore.put(tenantId, "external-submission/bootstrap", pkg.getBytes(StandardCharsets.UTF_8));
        byte[] bytes = objectStore.get(ref);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("bootstrapReady", true);
        r.put("submissionPackageRef", ref);
        r.put("packageSize", bytes == null ? 0 : bytes.length);
        r.put("regulations", List.of("GDPR", "PIPL", "等保2.0", "ISO27001"));
        r.put("templates", List.of("tpl-1", "tpl-3", "tpl-4"));
        r.put("contact", "compliance@corp");
        return r;
    }

    // ---- helpers ----

    private ReportSubscriptionEntity requireOwned(String id) {
        ReportSubscriptionEntity e = subRepo.findById(id)
                .orElseThrow(() -> new NotFoundException("订阅不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private ReportSubscription toDto(ReportSubscriptionEntity e) {
        return new ReportSubscription(
                e.getId(), e.getTemplateId(), e.getTemplateName(), e.getCron(), e.getCronLabel(),
                parseList(e.getRecipients()), e.getFormat(), e.getEnabled(),
                e.getCreatedAt() == null ? null : e.getCreatedAt().toString(),
                e.getLastSentAt() == null ? null : e.getLastSentAt().toString(),
                e.getNextSendAt() == null ? null : e.getNextSendAt().toString()
        );
    }

    private ReportTemplate tpl(String id, String name, String category, List<String> regs, List<String> formats, int pages) {
        return new ReportTemplate(id, name, name + " 描述", category, regs, "2026-03-01T08:00:00Z", formats, pages);
    }

    @SuppressWarnings("unchecked")
    private List<String> parseList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, List.class);
        } catch (Exception e) {
            return List.of();
        }
    }

    private String toJson(Object o) {
        if (o == null) return null;
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            return null;
        }
    }
}

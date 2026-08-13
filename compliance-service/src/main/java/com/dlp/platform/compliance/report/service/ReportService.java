package com.dlp.platform.compliance.report.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.compliance.report.api.ReportApi;
import com.dlp.platform.compliance.report.repository.ReportHistoryEntity;
import com.dlp.platform.compliance.report.repository.ReportHistoryJpaRepository;
import com.dlp.platform.compliance.report.repository.ReportJobEntity;
import com.dlp.platform.compliance.report.repository.ReportJobJpaRepository;
import com.dlp.platform.compliance.report.repository.ReportSubscriptionEntity;
import com.dlp.platform.compliance.report.repository.ReportSubscriptionJpaRepository;
import com.dlp.platform.compliance.report.repository.ReportTemplateEntity;
import com.dlp.platform.compliance.report.repository.ReportTemplateJpaRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 报表域服务（design.md §3.11 报表模板/调度 PG）。
 * - 报表模板：list（按 category 过滤）
 * - 报表生成：建 job（pending）→ 渲染 → 上传对象存储 → 记录 history → 标记 job completed → 返回 jobId（同步）
 * - 报表历史：list（分页 + category 过滤）
 * - 报表订阅（定时调度）：list/create/update/delete
 * <p>JSON 列（applicable_regulations/formats/recipients）用 ObjectMapper 读写 TEXT。
 */
@Service
public class ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);
    private static final TypeReference<List<String>> STR_LIST = new TypeReference<>() {
    };

    private final ReportTemplateJpaRepository templates;
    private final ReportSubscriptionJpaRepository subscriptions;
    private final ReportHistoryJpaRepository history;
    private final ReportJobJpaRepository jobs;
    private final ObjectStore objectStore;
    private final TenantGuard guard;
    private final ObjectMapper mapper;
    private final ReportRenderer renderer;

    public ReportService(ReportTemplateJpaRepository templates,
                         ReportSubscriptionJpaRepository subscriptions,
                         ReportHistoryJpaRepository history,
                         ReportJobJpaRepository jobs,
                         ObjectStore objectStore, TenantGuard guard, ObjectMapper mapper,
                         ReportRenderer renderer) {
        this.templates = templates;
        this.subscriptions = subscriptions;
        this.history = history;
        this.jobs = jobs;
        this.objectStore = objectStore;
        this.guard = guard;
        this.mapper = mapper;
        this.renderer = renderer;
    }

    // ── 报表模板 ───────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ReportApi.ReportTemplate> listTemplates(String category) {
        String tenantId = guard.currentTenantId();
        List<ReportTemplateEntity> rows = (category == null || category.isBlank() || "all".equalsIgnoreCase(category))
                ? templates.findByTenantId(tenantId)
                : templates.findByTenantIdAndCategory(tenantId, category);
        return rows.stream().map(this::toTemplate).toList();
    }

    // ── 报表生成 ───────────────────────────────────────────────

    /**
     * 生成报表（同步）：建 pending job → 渲染 → 上传对象存储 → 记录 history → 标记 completed。
     * 返回 jobId。前端轮询 getJobStatus 取进度（同步生成下立即 completed）。
     */
    /**
     * 提交报表生成任务（异步）：建 pending job 并返回 jobId。
     * 实际渲染由 {@code ReportGenerationWorker} 异步处理；前端轮询 getJobStatus 取进度。
     */
    @Transactional
    public String generate(ReportApi.GenerateReportRequest req) {
        String tenantId = guard.currentTenantId();
        if (req.templateId() == null || req.templateId().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "templateId 不能为空");
        }
        if (req.format() == null || req.format().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "format 不能为空");
        }
        ReportTemplateEntity tpl = templates.findById(req.templateId())
                .filter(t -> t.getTenantId().equals(tenantId))
                .orElseThrow(() -> new NotFoundException("报表模板不存在：" + req.templateId()));

        String jobId = "rj-" + UUID.randomUUID();
        ReportJobEntity job = new ReportJobEntity();
        job.setJobId(jobId);
        job.setTenantId(tenantId);
        job.setTemplateId(tpl.getId());
        job.setFormat(req.format());
        job.setStatus("pending");
        job.setProgress(0);
        job.setStartedAt(Instant.now());
        jobs.save(job);
        log.info("报表任务已提交（pending）tenantId={} jobId={} templateId={}", tenantId, jobId, tpl.getId());
        return jobId;
    }

    /**
     * 异步处理单个报表任务：running → 渲染 → 上传对象存储 → 记录 history → completed。
     * 失败标记 failed。由 {@code ReportGenerationWorker} 调用，亦可单测直接调用。
     * 使用 job 自带的 tenantId（不依赖 TenantContextHolder，可在调度线程运行）。
     */
    @Transactional
    public void processJob(String jobId) {
        ReportJobEntity job = jobs.findById(jobId).orElse(null);
        if (job == null || "completed".equals(job.getStatus()) || "failed".equals(job.getStatus())) {
            return;
        }
        String tenantId = job.getTenantId();
        ReportTemplateEntity tpl = templates.findById(job.getTemplateId())
                .filter(t -> t.getTenantId().equals(tenantId))
                .orElse(null);
        if (tpl == null) {
            failJob(job, "模板不存在：" + job.getTemplateId());
            return;
        }
        job.setStatus("running");
        job.setProgress(20);
        jobs.save(job);
        try {
            byte[] content = renderer.render(tpl,
                    new ReportApi.GenerateReportRequest(tpl.getId(), job.getFormat(), null, null));
            String objectRef = objectStore.put(tenantId, "report-" + jobId, content);

            job.setProgress(100);
            job.setStatus("completed");
            job.setCompletedAt(Instant.now());
            job.setDownloadUrl(objectRef);
            jobs.save(job);

            recordHistory(tenantId, tpl, job.getFormat(), objectRef, content.length);
            touchTemplateGenerated(tpl);
            log.info("报表生成完成 tenantId={} jobId={} templateId={} bytes={}",
                    tenantId, jobId, tpl.getId(), content.length);
        } catch (Exception e) {
            failJob(job, e.getMessage());
            log.error("报表生成失败 tenantId={} jobId={} templateId={}", tenantId, jobId, tpl.getId(), e);
        }
    }

    private void failJob(ReportJobEntity job, String error) {
        job.setStatus("failed");
        job.setCompletedAt(Instant.now());
        job.setError(error);
        jobs.save(job);
    }

    @Transactional(readOnly = true)
    public ReportApi.ReportJob getJobStatus(String jobId) {
        String tenantId = guard.currentTenantId();
        ReportJobEntity job = jobs.findById(jobId)
                .filter(j -> j.getTenantId().equals(tenantId))
                .orElseThrow(() -> new NotFoundException("报表任务不存在：" + jobId));
        return new ReportApi.ReportJob(job.getJobId(), job.getStatus(), job.getProgress(),
                iso(job.getStartedAt()), job.getTemplateId(), job.getFormat(), job.getDownloadUrl());
    }

    // ── 报表历史 ───────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> listHistory(Integer page, Integer size, String category) {
        String tenantId = guard.currentTenantId();
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 20 : Math.min(size, 100);
        PageRequest pr = PageRequest.of(p - 1, s, Sort.by(Sort.Direction.DESC, "generatedAt"));
        Page<ReportHistoryEntity> result = (category == null || category.isBlank() || "all".equalsIgnoreCase(category))
                ? history.findByTenantId(tenantId, pr)
                : history.findByTenantIdAndCategory(tenantId, category, pr);
        List<ReportApi.ReportHistoryItem> items = result.stream().map(this::toHistoryItem).toList();
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("items", items);
        resp.put("total", result.getTotalElements());
        return resp;
    }

    // ── 报表订阅（调度） ────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ReportApi.ReportSubscription> listSubscriptions() {
        String tenantId = guard.currentTenantId();
        return subscriptions.findByTenantId(tenantId).stream()
                .map(e -> toSubscription(e, templateName(e.getTemplateId(), tenantId))).toList();
    }

    @Transactional
    public ReportApi.ReportSubscription createSubscription(ReportApi.SubscriptionRequest req) {
        String tenantId = guard.currentTenantId();
        validateSubscription(req);
        ReportTemplateEntity tpl = templates.findById(req.templateId())
                .filter(t -> t.getTenantId().equals(tenantId))
                .orElseThrow(() -> new NotFoundException("报表模板不存在：" + req.templateId()));
        ReportSubscriptionEntity e = new ReportSubscriptionEntity();
        e.setId("rs-" + UUID.randomUUID());
        e.setTenantId(tenantId);
        e.setTemplateId(tpl.getId());
        e.setCron(req.cron());
        e.setCronLabel(req.cronLabel() == null ? req.cron() : req.cronLabel());
        e.setRecipients(writeJson(req.recipients()));
        e.setFormat(req.format());
        e.setEnabled(req.enabled() == null || req.enabled());
        e.setCreatedAt(Instant.now());
        subscriptions.save(e);
        return toSubscription(e, tpl.getName());
    }

    @Transactional
    public Map<String, Object> updateSubscription(String id, ReportApi.SubscriptionRequest req) {
        String tenantId = guard.currentTenantId();
        ReportSubscriptionEntity e = subscriptions.findById(id)
                .filter(s -> s.getTenantId().equals(tenantId))
                .orElseThrow(() -> new NotFoundException("订阅不存在：" + id));
        if (req.cron() != null) {
            e.setCron(req.cron());
        }
        if (req.cronLabel() != null) {
            e.setCronLabel(req.cronLabel());
        }
        if (req.recipients() != null) {
            e.setRecipients(writeJson(req.recipients()));
        }
        if (req.format() != null) {
            e.setFormat(req.format());
        }
        if (req.enabled() != null) {
            e.setEnabled(req.enabled());
        }
        subscriptions.save(e);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("id", id);
        return resp;
    }

    @Transactional
    public Map<String, Object> deleteSubscription(String id) {
        String tenantId = guard.currentTenantId();
        ReportSubscriptionEntity e = subscriptions.findById(id)
                .filter(s -> s.getTenantId().equals(tenantId))
                .orElseThrow(() -> new NotFoundException("订阅不存在：" + id));
        subscriptions.delete(e);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        return resp;
    }

    // ── helpers ────────────────────────────────────────────────

    private void recordHistory(String tenantId, ReportTemplateEntity tpl, String format,
                               String downloadUrl, long bytes) {
        ReportHistoryEntity h = new ReportHistoryEntity();
        h.setId("rh-" + UUID.randomUUID());
        h.setTenantId(tenantId);
        h.setTemplateId(tpl.getId());
        h.setTemplateName(tpl.getName());
        h.setName(tpl.getName() + " - " + Instant.now());
        h.setGeneratedAt(Instant.now());
        h.setGeneratedBy("system");
        h.setSize(humanSize(bytes));
        h.setFormat(format);
        h.setStatus("completed");
        h.setDownloadUrl(downloadUrl);
        h.setCategory(tpl.getCategory());
        h.setCreatedAt(Instant.now());
        history.save(h);
    }

    private void touchTemplateGenerated(ReportTemplateEntity tpl) {
        tpl.setLastGeneratedAt(Instant.now());
        tpl.setUpdatedAt(Instant.now());
        templates.save(tpl);
    }

    private void validateSubscription(ReportApi.SubscriptionRequest req) {
        if (req.templateId() == null || req.templateId().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "templateId 不能为空");
        }
        if (req.cron() == null || req.cron().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "cron 不能为空");
        }
        if (req.format() == null || req.format().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "format 不能为空");
        }
        if (req.recipients() == null || req.recipients().isEmpty()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "recipients 不能为空");
        }
    }

    private String templateName(String templateId, String tenantId) {
        return templates.findById(templateId)
                .filter(t -> t.getTenantId().equals(tenantId))
                .map(ReportTemplateEntity::getName).orElse(null);
    }

    private ReportApi.ReportTemplate toTemplate(ReportTemplateEntity e) {
        return new ReportApi.ReportTemplate(
                e.getId(), e.getName(), e.getDescription(), e.getCategory(),
                readStrList(e.getApplicableRegulations()), iso(e.getLastGeneratedAt()),
                readStrList(e.getFormats()), e.getEstimatedPages());
    }

    private ReportApi.ReportHistoryItem toHistoryItem(ReportHistoryEntity e) {
        return new ReportApi.ReportHistoryItem(
                e.getId(), e.getTemplateId(), e.getTemplateName(), e.getName(),
                iso(e.getGeneratedAt()), e.getGeneratedBy(), e.getSize(), e.getFormat(),
                e.getStatus(), e.getDownloadUrl(), e.getCategory());
    }

    private ReportApi.ReportSubscription toSubscription(ReportSubscriptionEntity e, String templateName) {
        return new ReportApi.ReportSubscription(
                e.getId(), e.getTemplateId(), templateName, e.getCron(), e.getCronLabel(),
                readStrList(e.getRecipients()), e.getFormat(), e.isEnabled(),
                iso(e.getCreatedAt()), iso(e.getLastSentAt()), iso(e.getNextSendAt()));
    }

    private List<String> readStrList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> list = mapper.readValue(json, STR_LIST);
            return list == null ? List.of() : list;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String writeJson(List<String> list) {
        try {
            return mapper.writeValueAsString(list == null ? new ArrayList<>() : list);
        } catch (Exception ex) {
            throw new BusinessRuleException(ErrorCode.STORAGE_UNAVAILABLE, "序列化失败：" + ex.getMessage());
        }
    }

    private static String humanSize(long bytes) {
        if (bytes < 1024) {
            return bytes + "B";
        }
        if (bytes < 1024 * 1024) {
            return String.format("%.1fKB", bytes / 1024.0);
        }
        return String.format("%.1fMB", bytes / (1024.0 * 1024));
    }

    private static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }
}

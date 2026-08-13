package com.dlp.platform.compliance.report.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.compliance.report.api.ReportApi;
import com.dlp.platform.compliance.report.repository.ReportSubscriptionEntity;
import com.dlp.platform.compliance.report.repository.ReportSubscriptionJpaRepository;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * 报表订阅调度器（design.md §3.11 报表调度）。
 * 周期性（默认 60s）扫启用的订阅，到期（next_send_at <= now 或 null）则触发报表生成，
 * 并按 cron 计算 next_send_at。每次触发设置租户上下文（generate 依赖 guard）。
 */
@Component
public class ReportSubscriptionScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReportSubscriptionScheduler.class);

    private final ReportSubscriptionJpaRepository subscriptions;
    private final ReportService reportService;

    public ReportSubscriptionScheduler(ReportSubscriptionJpaRepository subscriptions, ReportService reportService) {
        this.subscriptions = subscriptions;
        this.reportService = reportService;
    }

    @Scheduled(fixedDelayString = "${dlp.reports.schedule-fixed-delay-ms:60000}")
    @SchedulerLock(name = "report-subscription-scheduler", lockAtMostFor = "PT4M", lockAtLeastFor = "PT1S")
    public void scanDueSubscriptions() {
        List<ReportSubscriptionEntity> subs = subscriptions.findByEnabledTrue();
        if (subs.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        for (ReportSubscriptionEntity sub : subs) {
            if (sub.getNextSendAt() != null && sub.getNextSendAt().isAfter(now)) {
                continue; // 未到期
            }
            try {
                TenantContextHolder.set(new TenantContext(sub.getTenantId(), UUID.randomUUID().toString()));
                String jobId = reportService.generate(new ReportApi.GenerateReportRequest(
                        sub.getTemplateId(), sub.getFormat(), null, null));
                sub.setLastSentAt(now);
                // CronExpression.next(Instant) 不支持 DayOfWeek 等日期字段，用 LocalDateTime 计算
                LocalDateTime nextLdt = CronExpression.parse(sub.getCron())
                        .next(LocalDateTime.ofInstant(now, ZoneOffset.UTC));
                sub.setNextSendAt(nextLdt == null ? null : nextLdt.toInstant(ZoneOffset.UTC));
                subscriptions.save(sub);
                log.info("订阅触发报表生成 subId={} jobId={} nextSendAt={}",
                        sub.getId(), jobId, sub.getNextSendAt());
            } catch (Exception e) {
                log.warn("订阅触发失败 subId={}: {}", sub.getId(), e.getMessage());
            } finally {
                TenantContextHolder.clear();
            }
        }
    }
}

package com.dlp.platform.compliance.report.service;

import com.dlp.platform.compliance.report.repository.ReportJobEntity;
import com.dlp.platform.compliance.report.repository.ReportJobJpaRepository;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 报表生成异步 worker（design.md §3.11 报表调度）。
 * 周期性（默认 5s）拉取 pending 任务，逐个 {@link ReportService#processJob} 处理。
 * 单任务失败不阻断其他任务。@Scheduled 由 {@code @EnableScheduling} 启用。
 */
@Component
public class ReportGenerationWorker {

    private static final Logger log = LoggerFactory.getLogger(ReportGenerationWorker.class);

    private final ReportJobJpaRepository jobs;
    private final ReportService reportService;

    public ReportGenerationWorker(ReportJobJpaRepository jobs, ReportService reportService) {
        this.jobs = jobs;
        this.reportService = reportService;
    }

    @Scheduled(fixedDelayString = "${dlp.reports.generate-fixed-delay-ms:5000}")
    @SchedulerLock(name = "report-generate-worker", lockAtMostFor = "PT4M", lockAtLeastFor = "PT1S")
    public void processPendingJobs() {
        List<ReportJobEntity> pending = jobs.findByStatusOrderByStartedAtAsc("pending");
        if (pending.isEmpty()) {
            return;
        }
        log.debug("处理报表任务 count={}", pending.size());
        for (ReportJobEntity job : pending) {
            try {
                reportService.processJob(job.getJobId());
            } catch (Exception e) {
                log.warn("报表任务处理异常 jobId={}: {}", job.getJobId(), e.getMessage());
            }
        }
    }
}

package com.dlp.platform.compliance.report.service;

import com.dlp.platform.compliance.report.repository.ReportJobEntity;
import com.dlp.platform.compliance.report.repository.ReportJobJpaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 报表生成 worker 单元测试（mock ReportJobJpaRepository + ReportService）。
 * 覆盖无 pending 跳过、逐个 processJob、单任务异常不阻断后续。
 */
@ExtendWith(MockitoExtension.class)
class ReportGenerationWorkerTest {

    @Mock ReportJobJpaRepository jobs;
    @Mock ReportService reportService;

    private ReportGenerationWorker worker() {
        return new ReportGenerationWorker(jobs, reportService);
    }

    private ReportJobEntity job(String jobId) {
        ReportJobEntity e = new ReportJobEntity();
        e.setJobId(jobId);
        e.setTenantId("t-default");
        e.setTemplateId("tpl-1");
        e.setFormat("pdf");
        e.setStatus("pending");
        e.setProgress(0);
        e.setStartedAt(Instant.now());
        return e;
    }

    @Test
    void noPending_noop() {
        when(jobs.findByStatusOrderByStartedAtAsc("pending")).thenReturn(List.of());
        worker().processPendingJobs();
        verify(reportService, never()).processJob(anyString());
    }

    @Test
    void pendingEach_processedInOrder() {
        ReportJobEntity a = job("rj-1");
        ReportJobEntity b = job("rj-2");
        when(jobs.findByStatusOrderByStartedAtAsc("pending")).thenReturn(List.of(a, b));
        worker().processPendingJobs();
        verify(reportService).processJob("rj-1");
        verify(reportService).processJob("rj-2");
    }

    @Test
    void oneJobThrows_continuesToNext() {
        ReportJobEntity a = job("rj-1");
        ReportJobEntity b = job("rj-2");
        when(jobs.findByStatusOrderByStartedAtAsc("pending")).thenReturn(List.of(a, b));
        doThrow(new RuntimeException("render fail")).when(reportService).processJob("rj-1");

        worker().processPendingJobs(); // 不应向上抛
        verify(reportService).processJob("rj-1");
        verify(reportService).processJob("rj-2");
    }
}

package com.dlp.platform.soar.domain;

import com.dlp.platform.common.enums.JobStatus;

import java.time.Instant;
import java.util.List;

/** 一次 Playbook_Run 执行实例（Req 8.1/8.5/8.8）。 */
public record PlaybookRun(
        String jobId, String tenantId, String playbookId, String incidentId,
        JobStatus status, int totalSteps, int completedSteps, String lastError,
        Instant startedAt, Instant finishedAt
) {
    public PlaybookRun {
        if (startedAt == null) {
            startedAt = Instant.now();
        }
    }
}

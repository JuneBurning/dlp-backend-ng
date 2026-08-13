package com.dlp.platform.soar.api;

import com.dlp.platform.common.enums.JobStatus;

/** 任务状态（Req 8.5/8.6）。 */
public record JobStatusResponse(String jobId, JobStatus status, int totalSteps, int completedSteps, String lastError) {
}

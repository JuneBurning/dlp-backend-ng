package com.dlp.platform.soar.api;

import com.dlp.platform.common.enums.JobStatus;

/** playbook 触发结果（Req 8.1）。 */
public record TriggerResult(String jobId, JobStatus status) {
}

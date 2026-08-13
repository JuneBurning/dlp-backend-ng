package com.dlp.platform.soar.workflow;

import com.dlp.platform.common.enums.JobStatus;

/**
 * Temporal 工作流输出（需 Temporal 序列化）。承载最终状态/已完成步骤数/错误描述。
 * 由 {@code TemporalWorkflowEngine} 映射回 {@code PlaybookRun} 并持久化。
 */
public record PlaybookRunOutcome(JobStatus status, int completedSteps, String error) {
}

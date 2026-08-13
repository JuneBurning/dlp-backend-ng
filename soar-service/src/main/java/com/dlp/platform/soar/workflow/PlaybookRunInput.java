package com.dlp.platform.soar.workflow;

import java.util.List;
import java.util.Map;

import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Playbook;

/**
 * Temporal 工作流输入（需 Temporal 序列化）。承载 run 标识 + 预加载的步骤与动作 + 重试参数。
 * 动作由 {@code TemporalWorkflowEngine} 在启动前从 SoarStore 预加载，工作流内不再访问 DB（确定性）。
 */
public record PlaybookRunInput(
        String jobId,
        String tenantId,
        List<Playbook.PlaybookStep> steps,
        Map<String, Action> actions,
        int retryMaxAttempts,
        long retryInitialMs,
        long retryMaxMs
) {
}

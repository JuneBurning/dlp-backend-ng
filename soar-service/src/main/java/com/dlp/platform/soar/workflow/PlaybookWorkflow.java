package com.dlp.platform.soar.workflow;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * SOAR playbook Temporal 工作流（design.md §4.12/§8：playbook 有状态编排）。
 * 同步阻塞执行（{@code newWorkflowStub(...).runPlaybook(input)} 阻塞至完成），
 * 保证最终状态 ∈ {completed, failed, compensated}（Property 6：编排可靠性，Temporal 保证）。
 */
@WorkflowInterface
public interface PlaybookWorkflow {

    @WorkflowMethod
    PlaybookRunOutcome runPlaybook(PlaybookRunInput input);
}

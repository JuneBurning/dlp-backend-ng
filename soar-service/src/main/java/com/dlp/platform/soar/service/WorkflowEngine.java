package com.dlp.platform.soar.service;

import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;

/**
 * 工作流引擎抽象（design.md §4.12/§8：SOAR playbook 编排引擎=Temporal）。
 * 执行 playbook：逐步骤执行动作，失败指数退避重试，耗尽后执行补偿事务（saga），
 * 保证最终状态 ∈ {completed, failed, compensated}（Req 8.8/8.9/8.10）。
 * <p>实现：{@link InMemoryWorkflowEngine}（默认，同步内存）/ {@code TemporalWorkflowEngine}（{@code dlp.soar.engine.provider=temporal}）。
 */
public interface WorkflowEngine {

    /**
     * 同步执行 playbook，返回最终态的 run（已写入存储）。
     * Temporal 实现通过 {@code WorkflowClient.newWorkflowStub(...).runPlaybook(input)} 阻塞至完成，保持同步语义。
     */
    PlaybookRun runPlaybook(PlaybookRun run, Playbook playbook);
}

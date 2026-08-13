package com.dlp.platform.soar.workflow;

import com.dlp.platform.soar.domain.Action;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

import java.util.Map;

/**
 * SOAR playbook 动作活动（design.md §4.12：动作执行/补偿封装为 Temporal Activity）。
 * 实现委托给 {@link com.dlp.platform.soar.service.ActionExecutor}（第三方集成调用抽象）。
 * 失败抛 {@code ActionFailedException} → Temporal 按 RetryOptions 自动重试。
 */
@ActivityInterface
public interface PlaybookActivities {

    /** 执行动作。attempt 由活动上下文获取（{@code Activity.getExecutionContext().getInfo().getAttempt()}）。 */
    @ActivityMethod
    void executeAction(Action action, Map<String, Object> params);

    /** 补偿（saga 逆序回滚）一个已成功执行的动作（Req 8.10）。 */
    @ActivityMethod
    void compensateAction(Action action, Map<String, Object> params);
}

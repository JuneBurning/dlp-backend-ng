package com.dlp.platform.soar.workflow;

import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.service.ActionExecutor;
import io.temporal.activity.Activity;

import java.util.Map;

/**
 * {@link PlaybookActivities} 实现：委托给 {@link ActionExecutor}。
 * attempt 取自 Temporal 活动上下文（{@code Activity.getExecutionContext().getInfo().getAttempt()}）。
 */
public class PlaybookActivitiesImpl implements PlaybookActivities {

    private final ActionExecutor executor;

    public PlaybookActivitiesImpl(ActionExecutor executor) {
        this.executor = executor;
    }

    @Override
    public void executeAction(Action action, Map<String, Object> params) {
        int attempt = Activity.getExecutionContext().getInfo().getAttempt();
        executor.execute(action, params, attempt); // 失败抛 ActionFailedException → Temporal 重试
    }

    @Override
    public void compensateAction(Action action, Map<String, Object> params) {
        int attempt = Activity.getExecutionContext().getInfo().getAttempt();
        executor.compensate(action, params, attempt);
    }
}

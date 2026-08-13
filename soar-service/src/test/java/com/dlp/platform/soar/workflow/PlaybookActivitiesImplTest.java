package com.dlp.platform.soar.workflow;

import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.service.ActionExecutor;
import io.temporal.activity.Activity;
import io.temporal.activity.ActivityExecutionContext;
import io.temporal.activity.ActivityInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link PlaybookActivitiesImpl} 单元测试：验证 executeAction/compensateAction 从
 * Temporal 活动上下文取 attempt 并委托给 {@link ActionExecutor}。
 *
 * <p>实现通过 {@link Activity#getExecutionContext()} 静态获取上下文，该方法仅在 Temporal
 * 活动执行线程内有效。这里用 {@link MockedStatic} 桩出上下文以隔离驱动，不启动 Temporal worker。
 * 端到端（含真实活动上下文）覆盖见 {@code TemporalPlaybookWorkflowTest}。
 */
@ExtendWith(MockitoExtension.class)
class PlaybookActivitiesImplTest {

    @Mock
    private ActionExecutor executor;

    private Action action(String id) {
        return new Action(id, "t1", id, List.of(), 0, false);
    }

    @Test
    void executeAction_delegatesWithAttemptFromContext() {
        PlaybookActivitiesImpl impl = new PlaybookActivitiesImpl(executor);
        Action action = action("a1");
        Map<String, Object> params = Map.of("k", "v");

        try (MockedStatic<Activity> mocked = mockStatic(Activity.class)) {
            ActivityExecutionContext ctx = mock(ActivityExecutionContext.class);
            ActivityInfo info = mock(ActivityInfo.class);
            when(ctx.getInfo()).thenReturn(info);
            when(info.getAttempt()).thenReturn(3);
            mocked.when(Activity::getExecutionContext).thenReturn(ctx);

            impl.executeAction(action, params);
        }
        verify(executor).execute(action, params, 3);
    }

    @Test
    void compensateAction_delegatesWithAttemptFromContext() {
        PlaybookActivitiesImpl impl = new PlaybookActivitiesImpl(executor);
        Action action = action("a2");
        Map<String, Object> params = Map.of();

        try (MockedStatic<Activity> mocked = mockStatic(Activity.class)) {
            ActivityExecutionContext ctx = mock(ActivityExecutionContext.class);
            ActivityInfo info = mock(ActivityInfo.class);
            when(ctx.getInfo()).thenReturn(info);
            when(info.getAttempt()).thenReturn(1);
            mocked.when(Activity::getExecutionContext).thenReturn(ctx);

            impl.compensateAction(action, params);
        }
        verify(executor).compensate(action, params, 1);
    }

    @Test
    void executeAction_propagatesExecutorFailure() {
        // ActionFailedException 应原样抛出（Temporal 据此重试）
        PlaybookActivitiesImpl impl = new PlaybookActivitiesImpl(executor);
        Action action = action("a3");
        Map<String, Object> params = Map.of();

        try (MockedStatic<Activity> mocked = mockStatic(Activity.class)) {
            ActivityExecutionContext ctx = mock(ActivityExecutionContext.class);
            ActivityInfo info = mock(ActivityInfo.class);
            when(ctx.getInfo()).thenReturn(info);
            when(info.getAttempt()).thenReturn(2);
            mocked.when(Activity::getExecutionContext).thenReturn(ctx);
            doThrow(new com.dlp.platform.soar.service.ActionFailedException("a3", 2, "boom"))
                    .when(executor).execute(action, params, 2);

            org.assertj.core.api.Assertions.assertThatThrownBy(() -> impl.executeAction(action, params))
                    .isInstanceOf(com.dlp.platform.soar.service.ActionFailedException.class);
        }
        verify(executor).execute(action, params, 2);
    }
}

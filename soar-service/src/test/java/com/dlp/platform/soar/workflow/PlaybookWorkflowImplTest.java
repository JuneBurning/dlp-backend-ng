package com.dlp.platform.soar.workflow;

import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Playbook;
import io.temporal.failure.ActivityFailure;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link PlaybookWorkflowImpl} 单元测试。
 *
 * <p>{@code runPlaybook}（@WorkflowMethod 入口）调用 {@link io.temporal.workflow.Workflow#newActivityStub}
 * 创建活动桩，必须在 Temporal 工作流执行上下文内运行，无法脱离 Temporal 单元测试。
 * 该路径已由 {@code TemporalPlaybookWorkflowTest}（基于 {@code TestWorkflowEnvironment}，
 * 进程内、无需 Docker/Temporal server）端到端覆盖（completed/failed/compensated 三态 + 持久化）。
 *
 * <p>本类覆盖可隔离的纯逻辑：私有 {@code compensate}（逆序补偿，任一失败即整体失败、
 * 失败后停止后续补偿）与 {@code messageOf}（错误消息提取）。
 */
@ExtendWith(MockitoExtension.class)
class PlaybookWorkflowImplTest {

    @Mock
    private PlaybookActivities activities;

    // ---- compensate ----

    @SuppressWarnings("unchecked")
    private boolean compensate(PlaybookActivities comp, Map<String, Action> actions,
                               List<Playbook.PlaybookStep> done) throws Exception {
        Method m = PlaybookWorkflowImpl.class.getDeclaredMethod(
                "compensate", PlaybookActivities.class, Map.class, List.class);
        m.setAccessible(true);
        try {
            return (boolean) m.invoke(new PlaybookWorkflowImpl(), comp, actions, done);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException re) {
                throw re;
            }
            throw e;
        }
    }

    private Playbook.PlaybookStep step(String actionId) {
        return new Playbook.PlaybookStep(actionId, Map.of());
    }

    @Test
    void compensate_allSucceed_returnsTrueAndReverseOrder() throws Exception {
        Map<String, Action> actions = new LinkedHashMap<>();
        actions.put("a1", new Action("a1", "t1", "n1", List.of(), 0, false));
        actions.put("a2", new Action("a2", "t1", "n2", List.of(), 0, false));
        actions.put("a3", new Action("a3", "t1", "n3", List.of(), 0, false));
        List<Playbook.PlaybookStep> done = List.of(step("a1"), step("a2"), step("a3"));

        boolean ok = compensate(activities, actions, done);

        assertThat(ok).isTrue();
        InOrder order = inOrder(activities);
        order.verify(activities).compensateAction(actions.get("a3"), Map.of());
        order.verify(activities).compensateAction(actions.get("a2"), Map.of());
        order.verify(activities).compensateAction(actions.get("a1"), Map.of());
    }

    @Test
    void compensate_emptyDone_returnsTrue() throws Exception {
        boolean ok = compensate(activities, new LinkedHashMap<>(), List.of());
        assertThat(ok).isTrue();
        verifyNoInteractions(activities);
    }

    @Test
    void compensate_oneThrowsActivityFailure_returnsFalse() throws Exception {
        Map<String, Action> actions = new LinkedHashMap<>();
        actions.put("a1", new Action("a1", "t1", "n1", List.of(), 0, false));
        actions.put("a2", new Action("a2", "t1", "n2", List.of(), 0, false));
        List<Playbook.PlaybookStep> done = List.of(step("a1"), step("a2"));

        // ActivityFailure 是 final 类；inline mock maker 可生成其 mock 且 instanceof ActivityFailure 成立，
        // 故 compensate 的 catch (ActivityFailure) 能捕获。
        ActivityFailure failure = mock(ActivityFailure.class);
        doThrow(failure).when(activities).compensateAction(any(), any());

        boolean ok = compensate(activities, actions, done);

        assertThat(ok).isFalse();
    }

    @Test
    void compensate_stopsAfterFirstFailure() throws Exception {
        Map<String, Action> actions = new LinkedHashMap<>();
        actions.put("a1", new Action("a1", "t1", "n1", List.of(), 0, false));
        actions.put("a2", new Action("a2", "t1", "n2", List.of(), 0, false));
        actions.put("a3", new Action("a3", "t1", "n3", List.of(), 0, false));
        List<Playbook.PlaybookStep> done = List.of(step("a1"), step("a2"), step("a3"));

        // a3（逆序第一个）补偿失败 → 整体失败，不应继续补偿 a2/a1
        ActivityFailure failure = mock(ActivityFailure.class);
        doThrow(failure).when(activities).compensateAction(eq(actions.get("a3")), any());

        boolean ok = compensate(activities, actions, done);

        assertThat(ok).isFalse();
        InOrder order = inOrder(activities);
        order.verify(activities).compensateAction(eq(actions.get("a3")), any());
        order.verifyNoMoreInteractions();
    }

    // ---- messageOf ----

    private String messageOf(ActivityFailure e) throws Exception {
        Method m = PlaybookWorkflowImpl.class.getDeclaredMethod("messageOf", ActivityFailure.class);
        m.setAccessible(true);
        return (String) m.invoke(null, e);
    }

    @Test
    void messageOf_causeWithMessage_returnsCauseMessage() throws Exception {
        ActivityFailure e = mock(ActivityFailure.class);
        when(e.getCause()).thenReturn(new RuntimeException("root cause boom"));
        assertThat(messageOf(e)).isEqualTo("root cause boom");
    }

    @Test
    void messageOf_causeNull_returnsOwnMessage() throws Exception {
        ActivityFailure e = mock(ActivityFailure.class);
        when(e.getCause()).thenReturn(null);
        when(e.getMessage()).thenReturn("top-level");
        assertThat(messageOf(e)).isEqualTo("top-level");
    }

    @Test
    void messageOf_causeMessageNull_returnsOwnMessage() throws Exception {
        ActivityFailure e = mock(ActivityFailure.class);
        when(e.getCause()).thenReturn(new RuntimeException()); // message 为 null
        when(e.getMessage()).thenReturn("fallback");
        assertThat(messageOf(e)).isEqualTo("fallback");
    }
}

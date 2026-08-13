package com.dlp.platform.soar.service;

import com.dlp.platform.soar.domain.Action;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 内存动作执行器单元测试。覆盖 permanentFail、failFirstN 前 N 次失败、正常成功、
 * 补偿失败标记、reset/clear。
 */
class InMemoryActionExecutorTest {

    private InMemoryActionExecutor executor;

    @BeforeEach
    void setup() {
        executor = new InMemoryActionExecutor();
    }

    private Action action(String id, int failFirstN, boolean permanentFail) {
        return new Action(id, "t-default", "act-" + id, List.of(), failFirstN, permanentFail);
    }

    @Test
    void execute_permanentFail_alwaysThrows() {
        Action a = action("a-perm", 0, true);
        assertThatThrownBy(() -> executor.execute(a, Map.of(), 1))
                .isInstanceOf(ActionFailedException.class);
        assertThatThrownBy(() -> executor.execute(a, Map.of(), 2))
                .isInstanceOf(ActionFailedException.class);
    }

    @Test
    void execute_failFirstN_failsThenSucceeds() {
        Action a = action("a-fn", 2, false);
        // 前两次失败
        assertThatThrownBy(() -> executor.execute(a, Map.of(), 1)).isInstanceOf(ActionFailedException.class);
        assertThatThrownBy(() -> executor.execute(a, Map.of(), 2)).isInstanceOf(ActionFailedException.class);
        // 第三次成功（不抛）
        executor.execute(a, Map.of(), 3);
        executor.execute(a, Map.of(), 4);
    }

    @Test
    void execute_normalAction_neverThrows() {
        Action a = action("a-ok", 0, false);
        executor.execute(a, Map.of(), 1);
        executor.execute(a, Map.of(), 2);
    }

    @Test
    void execute_failFirstNPerActionStateIsolated() {
        // 不同 actionId 计数独立
        Action a1 = action("iso-1", 1, false);
        Action a2 = action("iso-2", 1, false);
        assertThatThrownBy(() -> executor.execute(a1, Map.of(), 1)).isInstanceOf(ActionFailedException.class);
        // a2 第一次也应失败（与 a1 计数隔离）
        assertThatThrownBy(() -> executor.execute(a2, Map.of(), 1)).isInstanceOf(ActionFailedException.class);
        executor.execute(a1, Map.of(), 2);
        executor.execute(a2, Map.of(), 2);
    }

    @Test
    void compensate_defaultSucceeds_compensationFailingThrows() {
        Action a = action("a-comp", 0, false);
        executor.compensate(a, Map.of(), 1); // 默认补偿成功

        executor.markCompensationFailing("a-comp");
        assertThatThrownBy(() -> executor.compensate(a, Map.of(), 1))
                .isInstanceOf(ActionFailedException.class)
                .hasMessageContaining("compensation failure");
    }

    @Test
    void reset_clearsFailuresAndCompensationFlag() {
        Action a = action("a-reset", 1, false);
        assertThatThrownBy(() -> executor.execute(a, Map.of(), 1)).isInstanceOf(ActionFailedException.class);
        // reset 后第一次应再次失败（计数归零）
        executor.reset("a-reset");
        assertThatThrownBy(() -> executor.execute(a, Map.of(), 1)).isInstanceOf(ActionFailedException.class);
        executor.execute(a, Map.of(), 2);

        // reset 也清补偿标记
        executor.markCompensationFailing("a-reset");
        executor.reset("a-reset");
        executor.compensate(a, Map.of(), 1); // 不再抛
    }

    @Test
    void clear_resetsAllState() {
        Action a = action("a-clear", 1, false);
        assertThatThrownBy(() -> executor.execute(a, Map.of(), 1)).isInstanceOf(ActionFailedException.class);
        executor.markCompensationFailing("a-clear");
        executor.clear();
        // clear 后第一次再次失败（计数归零）
        assertThatThrownBy(() -> executor.execute(a, Map.of(), 1)).isInstanceOf(ActionFailedException.class);
        // 补偿标记也清除
        executor.compensate(a, Map.of(), 1);
    }
}

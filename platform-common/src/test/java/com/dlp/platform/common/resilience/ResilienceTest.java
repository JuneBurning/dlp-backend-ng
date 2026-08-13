package com.dlp.platform.common.resilience;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 容错与恢复单元测试（Req 18.1/18.2/18.4/18.5）。
 */
class ResilienceTest {

    @Test
    void circuitBreaker_opensAfterConsecutiveFailures() throws InterruptedException {
        CircuitBreaker cb = new CircuitBreaker(3, 50);
        assertThat(cb.allowRequest()).isTrue();
        cb.recordFailure();
        cb.recordFailure();
        assertThat(cb.allowRequest()).isTrue(); // 未达阈值
        cb.recordFailure(); // 第 3 次 → 打开
        assertThat(cb.isOpen()).isTrue();
        assertThat(cb.allowRequest()).isFalse();
        // 冷却到期 → 半开放
        Thread.sleep(60);
        assertThat(cb.allowRequest()).isTrue();
        cb.recordSuccess();
        assertThat(cb.isOpen()).isFalse();
    }

    @Test
    void healthChecker_marksUnhealthyAfterThreeFailures() {
        InMemoryHealthChecker checker = new InMemoryHealthChecker();
        checker.record("kafka", false);
        checker.record("kafka", false);
        assertThat(checker.isHealthy("kafka")).isTrue(); // 2 次未达阈值
        checker.record("kafka", false); // 第 3 次 → 不健康
        assertThat(checker.isHealthy("kafka")).isFalse();
        checker.record("kafka", true); // 恢复
        assertThat(checker.isHealthy("kafka")).isTrue();
    }

    @Test
    void checkpointStore_savesLatestAndRetains() {
        InMemoryCheckpointStore store = new InMemoryCheckpointStore();
        store.save("job1", 1L, "state-1");
        store.save("job1", 2L, "state-2");
        assertThat(store.latest("job1")).isPresent()
                .get().extracting(Checkpoint::checkpointId, Checkpoint::state)
                .containsExactly(2L, "state-2");
        assertThat(store.retained("job1")).isTrue(); // 检查点保留不删除（Req 18.3）
    }
}

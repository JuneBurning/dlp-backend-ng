package com.dlp.platform.soar.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 内存幂等存储单元测试。覆盖 existingJobId 空/命中、remember 后可查、
 * key 按 tenant+playbook+incident 隔离、覆盖更新 jobId、clear。
 */
class InMemoryIdempotencyStoreTest {

    private InMemoryIdempotencyStore store;

    @BeforeEach
    void setup() {
        store = new InMemoryIdempotencyStore();
    }

    @Test
    void existingJobId_noRecord_empty() {
        assertThat(store.existingJobId("t1", "pb1", "inc1")).isEmpty();
    }

    @Test
    void remember_thenExistingJobId_returnsJobId() {
        store.remember("t1", "pb1", "inc1", "job-1");
        assertThat(store.existingJobId("t1", "pb1", "inc1")).contains("job-1");
    }

    @Test
    void key_isolatedByTenantPlaybookIncident() {
        store.remember("t1", "pb1", "inc1", "job-a");
        // 任一维度不同都应查不到
        assertThat(store.existingJobId("t2", "pb1", "inc1")).isEmpty();
        assertThat(store.existingJobId("t1", "pb2", "inc1")).isEmpty();
        assertThat(store.existingJobId("t1", "pb1", "inc2")).isEmpty();
    }

    @Test
    void remember_overwritesPreviousJobId() {
        store.remember("t1", "pb1", "inc1", "job-1");
        store.remember("t1", "pb1", "inc1", "job-2");
        Optional<String> current = store.existingJobId("t1", "pb1", "inc1");
        assertThat(current).contains("job-2");
    }

    @Test
    void clear_removesAll() {
        store.remember("t1", "pb1", "inc1", "job-1");
        store.clear();
        assertThat(store.existingJobId("t1", "pb1", "inc1")).isEmpty();
    }
}

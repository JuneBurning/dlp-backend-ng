package com.dlp.platform.common.resilience;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InMemoryCheckpointStore} 单元测试（Req 18.1–18.3）：save/latest/retained/clear。
 * 检查点保留不删除；同名 job 多次 save 保留最新。
 */
class InMemoryCheckpointStoreTest {

    @Test
    void saveAndLatestReturnsMostRecent() {
        InMemoryCheckpointStore store = new InMemoryCheckpointStore();
        store.save("job-1", 1L, "state-1");
        store.save("job-1", 2L, "state-2");
        store.save("job-1", 3L, "state-3");

        assertThat(store.latest("job-1")).isPresent()
                .get().extracting(Checkpoint::jobId, Checkpoint::checkpointId, Checkpoint::state)
                .containsExactly("job-1", 3L, "state-3");
    }

    @Test
    void saveTracksCreatedAt() {
        InMemoryCheckpointStore store = new InMemoryCheckpointStore();
        long before = System.currentTimeMillis();
        store.save("job-1", 10L, "s");
        long after = System.currentTimeMillis();
        Checkpoint cp = store.latest("job-1").orElseThrow();
        assertThat(cp.createdAtMs()).isBetween(before, after);
    }

    @Test
    void latestMissingReturnsEmpty() {
        InMemoryCheckpointStore store = new InMemoryCheckpointStore();
        assertThat(store.latest("absent")).isEmpty();
    }

    @Test
    void retainedTrueForExistingJob() {
        InMemoryCheckpointStore store = new InMemoryCheckpointStore();
        store.save("job-1", 1L, "s");
        assertThat(store.retained("job-1")).isTrue();
    }

    @Test
    void retainedFalseForMissingJob() {
        InMemoryCheckpointStore store = new InMemoryCheckpointStore();
        assertThat(store.retained("absent")).isFalse();
    }

    @Test
    void multipleJobsTrackedSeparately() {
        InMemoryCheckpointStore store = new InMemoryCheckpointStore();
        store.save("job-1", 11L, "s1");
        store.save("job-2", 22L, "s2");
        store.save("job-3", 33L, "s3");

        assertThat(store.latest("job-2")).get()
                .extracting(Checkpoint::checkpointId).isEqualTo(22L);
        assertThat(store.latest("job-1")).get()
                .extracting(Checkpoint::state).isEqualTo("s1");
        assertThat(store.retained("job-3")).isTrue();
    }

    @Test
    void saveNullStateIsStored() {
        InMemoryCheckpointStore store = new InMemoryCheckpointStore();
        store.save("job-1", 1L, null);
        Checkpoint cp = store.latest("job-1").orElseThrow();
        assertThat(cp.state()).isNull();
    }

    @Test
    void clearRemovesAllCheckpoints() {
        InMemoryCheckpointStore store = new InMemoryCheckpointStore();
        store.save("job-1", 1L, "s1");
        store.save("job-2", 2L, "s2");
        store.clear();
        assertThat(store.latest("job-1")).isEmpty();
        assertThat(store.latest("job-2")).isEmpty();
        assertThat(store.retained("job-1")).isFalse();
    }
}

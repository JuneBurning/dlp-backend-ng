package com.dlp.platform.common.resilience;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存检查点存储（默认兜底）。保留检查点不删除（Req 18.3）。
 * 由 PlatformCommonAutoConfiguration 注册为 bean。
 */
public class InMemoryCheckpointStore implements CheckpointStore {

    private final ConcurrentHashMap<String, Checkpoint> latest = new ConcurrentHashMap<>();

    @Override
    public void save(String jobId, long checkpointId, String state) {
        latest.put(jobId, new Checkpoint(jobId, checkpointId, state, System.currentTimeMillis()));
    }

    @Override
    public Optional<Checkpoint> latest(String jobId) {
        return Optional.ofNullable(latest.get(jobId));
    }

    @Override
    public boolean retained(String jobId) {
        return latest.containsKey(jobId);
    }

    public void clear() {
        latest.clear();
    }
}

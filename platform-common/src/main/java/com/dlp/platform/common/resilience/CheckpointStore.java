package com.dlp.platform.common.resilience;

import java.util.Optional;

/**
 * 检查点存储（Flink checkpoint 抽象，Req 18.1–18.3）。
 * 正常运行每 ≤30s 生成一次；作业失败 60s 内从最近检查点恢复；无法恢复时保留检查点并告警。
 */
public interface CheckpointStore {

    /** 保存检查点。 */
    void save(String jobId, long checkpointId, String state);

    /** 最近检查点。 */
    Optional<Checkpoint> latest(String jobId);

    /** 检查点是否保留（不删除，Req 18.3）。 */
    boolean retained(String jobId);
}

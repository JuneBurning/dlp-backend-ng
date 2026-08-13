package com.dlp.platform.common.resilience;

/** 一次检查点快照（Req 18.1/18.2）。 */
public record Checkpoint(String jobId, long checkpointId, String state, long createdAtMs) {
}

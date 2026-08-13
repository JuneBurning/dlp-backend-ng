package com.dlp.platform.soar.repository;

import java.util.Optional;

/**
 * 触发幂等存储接缝（design.md §8: Redis 队列/幂等）。同一 (tenant, playbook, incident) 重复触发
 * 返回同一 jobId，避免告警重试导致 playbook 重复执行。内存实现为默认兜底（测试），
 * 真实实现对接 Redis（dlp.soar.idempotency.provider=redis）。
 */
public interface IdempotencyStore {

    /** 若该 (tenant, playbook, incident) 已有 jobId 则返回（幂等命中）。 */
    Optional<String> existingJobId(String tenantId, String playbookId, String incidentId);

    /** 记录 (tenant, playbook, incident) → jobId 映射。 */
    void remember(String tenantId, String playbookId, String incidentId, String jobId);
}

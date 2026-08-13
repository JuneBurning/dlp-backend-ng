package com.dlp.platform.audit.repository;

import java.time.Instant;
import java.util.Optional;

/**
 * 导出任务存储抽象（design.md §3.3：审计依赖 OpenSearch）。
 * 创建异步导出任务并返回任务标识（Req 3.5）。
 * <p>实现：{@link InMemoryExportJobStore}（默认）/ {@code OpenSearchExportJobStore}（{@code dlp.audit.export-store=opensearch}）。
 */
public interface ExportJobStore {

    record ExportJob(String jobId, String tenantId, String channel, String status, Instant createdAt) {
    }

    /** 创建导出任务，返回 jobId。 */
    String create(String tenantId, String channel);

    /** 按 jobId 取任务（含租户归属校验在服务层）。 */
    Optional<ExportJob> get(String jobId);
}

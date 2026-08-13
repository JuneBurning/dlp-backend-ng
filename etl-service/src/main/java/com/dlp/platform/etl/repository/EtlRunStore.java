package com.dlp.platform.etl.repository;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * ETL 运行历史存储抽象（参考项目无运行历史；本平台需租户级可观测 Req 14 且 controller 暴露 GET /runs）。
 * <p>实现：{@link InMemoryEtlRunStore}（默认，有界）/ {@code JpaEtlRunStore}（{@code dlp.etl.run-store=jpa}）。
 */
public interface EtlRunStore {

    record EtlRun(
            String runId,
            String tenantId,
            String sourceType,
            Instant startedAt,
            Instant finishedAt,
            String status,
            long accepted,
            long rejected,
            String errors
    ) {
        /** 构造一条已完成运行（startedAt 由起始毫秒推导，finishedAt 取当前）。 */
        public static EtlRun done(String runId, String tenantId, String sourceType, long startedAtMs,
                                  String status, long accepted, long rejected, String errors) {
            return new EtlRun(runId, tenantId, sourceType,
                    Instant.ofEpochMilli(startedAtMs), Instant.now(),
                    status, accepted, rejected, errors);
        }
    }

    /** 记录一条运行。 */
    void save(EtlRun run);

    /** 列某租户运行历史（分页）。 */
    Map<String, Object> forTenant(String tenantId, Integer page, Integer pageSize);

    /** 全租户/全局计数快照。 */
    Map<String, Object> stats();
}

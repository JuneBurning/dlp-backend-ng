package com.dlp.platform.common.model;

import com.dlp.platform.common.enums.EntityType;

import java.time.Instant;

/**
 * 同类群体偏离更新（flink-jobs 群体基线计算产出，经 {@code ueba-peer-deviations} Topic 交 ueba-service 落库）。
 *
 * <p>cohort = tenant + entityType。对窗口内同群组各成员的某度量均值序列做 Welford 得群体 mean/stddev，
 * 再算单实体相对群体的 z 偏离。design.md §3.6 同类群组支柱。
 *
 * @param tenantId      租户
 * @param entityType    实体类型（cohort 维度之一）
 * @param entityId      实体 ID
 * @param metric        行为度量名
 * @param cohortMean    群体该度量均值
 * @param cohortStddev  群体该度量标准差
 * @param entityValue   该实体该度量值
 * @param z             偏离度 = |entityValue-cohortMean|/cohortStddev（stddev=0 时为 0）
 * @param windowEnd     窗口结束时间
 */
public record PeerDeviationUpdate(
        String tenantId,
        EntityType entityType,
        String entityId,
        String metric,
        double cohortMean,
        double cohortStddev,
        double entityValue,
        double z,
        Instant windowEnd
) implements java.io.Serializable {
}

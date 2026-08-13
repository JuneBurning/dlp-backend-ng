package com.dlp.platform.common.model;

import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.ValidationException;

import java.time.Instant;

/**
 * 图数据库边（关系）。relType=derive 表示数据血缘。
 * 携带 tenantId 以支持图空间租户隔离（Req 13.4）。
 */
public record Relationship(
        String from,
        String to,
        String tenantId,
        RelType relType,
        double weight,
        Instant observedAt
) {

    public Relationship {
        if (from == null || from.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "from 不能为空");
        }
        if (to == null || to.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "to 不能为空");
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw new ValidationException(ErrorCode.TENANT_ID_MISSING, "Relationship 缺失 tenantId");
        }
        if (relType == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "relType 不能为空");
        }
        if (observedAt == null) {
            observedAt = Instant.now();
        }
    }
}

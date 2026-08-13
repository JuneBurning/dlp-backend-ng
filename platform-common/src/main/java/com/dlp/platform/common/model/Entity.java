package com.dlp.platform.common.model;

import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.ValidationException;

import java.util.Map;
import java.util.UUID;

/**
 * 图数据库顶点（UEBA 实体）。所有实体均携带 tenantId（Req 13.4）。
 */
public record Entity(
        String entityId,
        String tenantId,
        EntityType type,
        Map<String, Object> attributes,
        BehaviorBaseline baseline
) {

    public Entity {
        if (entityId == null || entityId.isBlank()) {
            entityId = UUID.randomUUID().toString();
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw new ValidationException(ErrorCode.TENANT_ID_MISSING, "Entity 缺失 tenantId");
        }
        if (type == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "EntityType 不能为空");
        }
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    /** 行为基线（ClickHouse/Redis 存基线明细）。 */
    public record BehaviorBaseline(double mean, double stddev, long sampleCount) {
    }
}

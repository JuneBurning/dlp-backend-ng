package com.dlp.platform.ueba.api;

import com.dlp.platform.common.enums.EntityType;

/** 实体清单条目（供前端 entity-master 列表页）。 */
public record EntityListItem(
        String entityId,
        EntityType type,
        double riskScore,
        String riskLevel,
        int peerGroupSize
) {
}

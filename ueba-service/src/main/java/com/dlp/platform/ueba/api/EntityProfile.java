package com.dlp.platform.ueba.api;

import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.Entity;

import java.util.List;
import java.util.Map;

/** 实体画像（Req 6.1）。 */
public record EntityProfile(
        String entityId, String tenantId, EntityType type,
        Map<String, Object> attributes, double riskScore,
        Entity.BehaviorBaseline baseline, List<String> peerGroup
) {
}

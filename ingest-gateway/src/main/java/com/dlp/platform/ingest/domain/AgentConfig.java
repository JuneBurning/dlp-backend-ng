package com.dlp.platform.ingest.domain;

import java.util.List;
import java.util.Map;

/**
 * Agent 心跳响应：当前适用的采集与策略配置及配置版本标识（Req 1.7）。
 */
public record AgentConfig(int configVersion, Map<String, Object> collectionConfig, List<String> policyRefs) {

    public AgentConfig {
        collectionConfig = collectionConfig == null ? Map.of() : Map.copyOf(collectionConfig);
        policyRefs = policyRefs == null ? List.of() : List.copyOf(policyRefs);
    }
}

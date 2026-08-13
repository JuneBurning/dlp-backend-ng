package com.dlp.flink.ueba;

import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.TelemetryEvent;

import java.util.Map;

/**
 * UEBA 键编码/解码工具。
 *
 * <p>实体键 {@code tenant|type|id}（SEP=0x1F 单元分隔符）；cohort 键 {@code tenant|type|metric}；
 * 风险键 {@code tenant:id}。
 */
public final class UebaKeys {

    /** 单元分隔符，避免与 entityId 内字符冲突。 */
    public static final char SEP = 0x1F;

    private UebaKeys() {
    }

    /** 从 TelemetryEvent 提取实体键（tenant  type  id）；无法判定时返回 null。 */
    public static String entityKeyOf(TelemetryEvent event) {
        if (event == null) {
            return null;
        }
        TelemetryEvent.EventSource src = event.source();
        String user = src == null ? null : src.user();
        String host = src == null ? null : src.host();
        String agent = src == null ? null : src.agentId();
        Map<String, String> labels = event.labels();
        String assetId = labels == null ? null : labels.get("asset_id");

        if (user != null && !user.isBlank()) {
            return entityKey(event.tenantId(), EntityType.USER, user);
        }
        if (host != null && !host.isBlank()) {
            return entityKey(event.tenantId(), EntityType.HOST, host);
        }
        if (assetId != null && !assetId.isBlank()) {
            return entityKey(event.tenantId(), EntityType.ASSET, assetId);
        }
        if (agent != null && !agent.isBlank()) {
            return entityKey(event.tenantId(), EntityType.ASSET, agent);
        }
        return null;
    }

    public static String entityKey(String tenantId, EntityType type, String entityId) {
        return tenantId + SEP + type.getCode() + SEP + entityId;
    }

    public static String[] parseEntityKey(String key) {
        return key.split(String.valueOf(SEP), 3);
    }

    public static String cohortKey(String tenantId, EntityType type, String metric) {
        return tenantId + SEP + type.getCode() + SEP + metric;
    }

    public static String riskKey(String tenantId, String entityId) {
        return tenantId + ":" + entityId;
    }
}

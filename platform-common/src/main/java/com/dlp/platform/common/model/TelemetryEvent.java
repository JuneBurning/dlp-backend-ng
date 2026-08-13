package com.dlp.platform.common.model;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.ValidationException;

import java.time.Instant;
import java.util.Map;

/**
 * 归一化遥测事件（ECS 风格）。写入 Kafka/ES/ClickHouse 的核心数据载体。
 * 强制携带非空 tenantId（Req 13.4）。
 */
public record TelemetryEvent(
        String eventId,
        String tenantId,
        Channel channel,
        Instant timestamp,
        EventSource source,
        Map<String, Object> payload,
        Map<String, String> labels
) implements java.io.Serializable {

    public TelemetryEvent {
        if (eventId == null || eventId.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "eventId 不能为空");
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw new ValidationException(ErrorCode.TENANT_ID_MISSING, "TelemetryEvent 缺失 tenantId");
        }
        if (channel == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "channel 不能为空");
        }
        if (timestamp == null) {
            timestamp = Instant.now();
        }
        payload = payload == null ? Map.of() : Map.copyOf(payload);
        labels = labels == null ? Map.of() : Map.copyOf(labels);
        if (source == null) {
            source = new EventSource(null, null, null, null);
        }
    }

    /** 事件来源（终端 Agent / 主机 / 用户 / IP）。 */
    public record EventSource(String agentId, String host, String user, String ip) implements java.io.Serializable {
    }
}

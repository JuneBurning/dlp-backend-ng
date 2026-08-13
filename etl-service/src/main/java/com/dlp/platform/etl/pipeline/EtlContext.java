package com.dlp.platform.etl.pipeline;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * ETL 数据载体（借签 secbrain data-etl {@code LogDataDTO} 的可变模式）。
 * <p>
 * 贯穿整条责任链，各 stage 读取并改写其字段，最后由 {@code PublishStage} 发布到 EventBus。
 * 携带 tenantId（Req 13 多租户隔离）、sourceType、traceId 跨阶段追踪，以及 timeMap 记录各阶段耗时。
 */
public final class EtlContext {

    private String tenantId;
    private String sourceType;
    private String traceId;
    private String rawInput;
    private Map<String, Object> parsed;
    private TelemetryEvent normalized;
    private Channel channel;
    private final Map<String, Object> metadata = new HashMap<>();
    private final Map<String, Long> timeMap = new HashMap<>();
    private boolean dirty;
    private String error;

    public static EtlContext init(String rawInput, String sourceType, String tenantId, String traceId) {
        EtlContext ctx = new EtlContext();
        ctx.rawInput = rawInput;
        ctx.sourceType = sourceType;
        ctx.tenantId = tenantId;
        ctx.traceId = traceId;
        ctx.timeMap.put("start_time", System.currentTimeMillis());
        ctx.metadata.put("ingestedAt", Instant.now().toString());
        return ctx;
    }

    public void addTiming(String stage, long ms) {
        timeMap.put(stage, ms);
    }

    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }

    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }

    public String getTraceId() { return traceId; }
    public void setTraceId(String traceId) { this.traceId = traceId; }

    public String getRawInput() { return rawInput; }
    public void setRawInput(String rawInput) { this.rawInput = rawInput; }

    public Map<String, Object> getParsed() { return parsed; }
    public void setParsed(Map<String, Object> parsed) { this.parsed = parsed; }

    public TelemetryEvent getNormalized() { return normalized; }
    public void setNormalized(TelemetryEvent normalized) { this.normalized = normalized; }

    public Channel getChannel() { return channel; }
    public void setChannel(Channel channel) { this.channel = channel; }

    public Map<String, Object> getMetadata() { return metadata; }

    public Map<String, Long> getTimeMap() { return timeMap; }

    public boolean isDirty() { return dirty; }
    public void setDirty(boolean dirty) { this.dirty = dirty; }

    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
}

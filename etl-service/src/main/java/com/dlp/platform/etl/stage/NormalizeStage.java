package com.dlp.platform.etl.stage;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.etl.pipeline.EtlContext;
import com.dlp.platform.etl.pipeline.PipelineBase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 归一化 stage：parsed Map → canonical {@link TelemetryEvent}。
 * 派生 {@link Channel}（SIEM/syslog→NETWORK，file audit→FILE，email→EMAIL，未知默认 NETWORK），
 * 构造 TelemetryEvent（eventId/tenantId/channel/timestamp/source/payload/labels）。
 * <p>借鉴 secbrain data-etl {@code TransformPipeline} 的"归一化输出"职责，但产出平台 canonical 类型。
 */
@Component
public class NormalizeStage extends PipelineBase<EtlContext> {

    private static final Logger log = LoggerFactory.getLogger(NormalizeStage.class);

    public NormalizeStage() {
        super("normalizeStage");
    }

    @Override
    public void process(EtlContext ctx) {
        long start = System.currentTimeMillis();
        Map<String, Object> parsed = ctx.getParsed() != null ? ctx.getParsed() : Map.of();
        Channel channel = deriveChannel(ctx.getSourceType(), parsed);
        String eventId = firstString(parsed, "eventId", "event_id", "id", "cef_signature_id");
        if (eventId == null || eventId.isBlank()) {
            eventId = UUID.randomUUID().toString();
        }
        Instant ts = parseTimestamp(parsed);
        TelemetryEvent.EventSource source = new TelemetryEvent.EventSource(
                firstString(parsed, "agentId", "agent_id"),
                firstString(parsed, "host", "hostname", "src_host"),
                firstString(parsed, "user", "username", "suser"),
                firstString(parsed, "ip", "src_ip", "sourceAddress")
        );
        Map<String, String> labels = new HashMap<>();
        labels.put("sourceType", ctx.getSourceType() == null ? "UNKNOWN" : ctx.getSourceType());
        labels.put("domain", domainFor(channel));
        // 元数据中字符串值透传为 label
        for (Map.Entry<String, Object> e : ctx.getMetadata().entrySet()) {
            if (e.getValue() instanceof String sv && !sv.isBlank()) {
                labels.putIfAbsent(e.getKey(), sv);
            }
        }

        TelemetryEvent event = new TelemetryEvent(
                eventId, ctx.getTenantId(), channel, ts, source,
                new HashMap<>(parsed), labels
        );
        ctx.setNormalized(event);
        ctx.setChannel(channel);
        forward(ctx);
        logCostTime(name, start);
    }

    /** 按来源类型/字段派生通道。 */
    static Channel deriveChannel(String sourceType, Map<String, Object> parsed) {
        String st = sourceType == null ? "" : sourceType.toUpperCase();
        switch (st) {
            case "FILE": return Channel.FILE;
            case "EMAIL": return Channel.EMAIL;
            case "IM": return Channel.IM;
            case "DEVICE": return Channel.DEVICE;
            case "SCREEN": return Channel.SCREEN;
            case "CLOUD": return Channel.CLOUD;
            case "AI": return Channel.AI;
            default: break;
        }
        // SIEM/SYSLOG/HTTP/EVENTBUS/KAFKA 等默认按网络流量通道
        Object channelRaw = parsed.get("channel");
        if (channelRaw instanceof String cs && !cs.isBlank()) {
            try {
                return Channel.fromCode(cs);
            } catch (IllegalArgumentException ignore) {
                // 落到默认
            }
        }
        return Channel.NETWORK;
    }

    /** domain 归类（同 flink-jobs 检测域约定）：network→network、cloud→cloud、其余→endpoint。 */
    static String domainFor(Channel channel) {
        if (channel == Channel.NETWORK) return "network";
        if (channel == Channel.CLOUD) return "cloud";
        return "endpoint";
    }

    private static Instant parseTimestamp(Map<String, Object> parsed) {
        for (String k : new String[]{"timestamp", "@timestamp", "time", "eventTime", "rt"}) {
            Object v = parsed.get(k);
            if (v instanceof String s && !s.isBlank()) {
                try {
                    return Instant.parse(s);
                } catch (Exception ignore) {
                    try {
                        return Instant.ofEpochMilli(Long.parseLong(s));
                    } catch (Exception ignore2) {
                        // 继续
                    }
                }
            }
        }
        return Instant.now();
    }

    private static String firstString(Map<String, Object> parsed, String... keys) {
        for (String k : keys) {
            Object v = parsed.get(k);
            if (v instanceof String s && !s.isBlank()) {
                return s;
            }
            if (v != null) {
                String s = String.valueOf(v);
                if (!s.isBlank()) {
                    return s;
                }
            }
        }
        return null;
    }
}

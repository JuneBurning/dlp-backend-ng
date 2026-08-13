package com.dlp.flink.netsec;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import org.apache.flink.api.common.functions.FlatMapFunction;
import org.apache.flink.util.Collector;

import java.util.Map;

/**
 * 从 TelemetryEvent 抽取网络连接事件（仅 NETWORK 通道）。
 *
 * <p>payload 期望字段（ECS 风格，缺失时降级）：
 * {@code src_ip / dst_ip / dst_port / src_port / protocol}；assetId 取 source.host 或 labels.asset_id。
 * 非 NETWORK 通道或字段缺失 → 不发射（降级，不阻断流）。
 */
public class NetworkEventExtractor implements FlatMapFunction<TelemetryEvent, NetworkEvent> {

    @Override
    public void flatMap(TelemetryEvent event, Collector<NetworkEvent> out) {
        if (event == null || event.channel() != Channel.NETWORK) {
            return;
        }
        Map<String, Object> p = event.payload();
        if (p == null || p.isEmpty()) {
            return;
        }
        String srcIp = str(p.get("src_ip"));
        String dstIp = str(p.get("dst_ip"));
        int dstPort = port(p.get("dst_port"));
        int srcPort = port(p.get("src_port"));
        String protocol = str(p.get("protocol"));
        if (srcIp == null && dstIp == null && dstPort == 0) {
            return;
        }
        String assetId = firstNonBlank(
                event.labels() == null ? null : event.labels().get("asset_id"),
                event.source() == null ? null : event.source().host(),
                event.source() == null ? null : event.source().agentId(),
                "unknown");
        out.collect(new NetworkEvent(
                event.tenantId(), event.eventId(), assetId, srcIp, dstIp,
                dstPort, srcPort, protocol, event.timestamp().toEpochMilli()));
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static int port(Object o) {
        if (o == null) {
            return 0;
        }
        try {
            return Integer.parseInt(String.valueOf(o));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return "unknown";
    }
}

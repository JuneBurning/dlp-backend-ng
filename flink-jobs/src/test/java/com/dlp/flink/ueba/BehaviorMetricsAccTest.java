package com.dlp.flink.ueba;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class BehaviorMetricsAccTest {

    private static TelemetryEvent event(String id, Instant ts, Channel ch, String action, String dstIp, Integer dstPort) {
        Map<String, Object> payload = new java.util.HashMap<>();
        if (action != null) {
            payload.put("action", action);
        }
        if (dstIp != null) {
            payload.put("dst_ip", dstIp);
        }
        if (dstPort != null) {
            payload.put("dst_port", dstPort);
        }
        return new TelemetryEvent(id, "t1", ch, ts,
                new TelemetryEvent.EventSource("agent-1", "host-1", null, null),
                payload, Map.of("asset_id", "host-1"));
    }

    @Test
    void multiMetricWelfordOverMinuteBuckets() {
        Instant t0 = Instant.parse("2024-01-01T01:00:00Z"); // 周一 09:00 上海，工作时段
        BehaviorMetricsAcc acc = new BehaviorMetricsAcc();
        // 分钟 0：3 个事件
        acc.add(event("e1", t0, Channel.NETWORK, "A", "10.0.0.1", 22));
        acc.add(event("e2", t0.plusSeconds(30), Channel.NETWORK, "B", "10.0.0.2", 22));
        acc.add(event("e3", t0.plusSeconds(40), Channel.NETWORK, "A", "10.0.0.1", 8080));
        // 分钟 1：1 个事件
        acc.add(event("e4", t0.plusSeconds(70), Channel.NETWORK, "C", null, null));

        Map<String, MetricStat> stats = acc.stats();

        // 全部 7 度量都在
        assertThat(stats).containsOnlyKeys("event_count", "distinct_action", "off_hours_count",
                "channel_diversity", "distinct_dst_ip", "distinct_dst_port", "file_access_count");

        // 桶 [3,1]：mean=2 stddev=sqrt(2) latest=1
        MetricStat ec = stats.get("event_count");
        assertThat(ec.sampleCount()).isEqualTo(2);
        assertThat(ec.mean()).isCloseTo(2.0, within(1e-9));
        assertThat(ec.stddev()).isCloseTo(Math.sqrt(2), within(1e-9));
        assertThat(ec.latestValue()).isEqualTo(1.0);

        // 桶 [2,1]：mean=1.5
        MetricStat da = stats.get("distinct_action");
        assertThat(da.mean()).isCloseTo(1.5, within(1e-9));
        assertThat(da.latestValue()).isEqualTo(1.0); // 桶1 distinct action = {C} = 1

        // 全 NETWORK → 桶 [1,1] mean=1 stddev=0
        MetricStat cd = stats.get("channel_diversity");
        assertThat(cd.mean()).isEqualTo(1.0);
        assertThat(cd.stddev()).isZero();

        // 工作时段 → off_hours 全 0
        assertThat(stats.get("off_hours_count").mean()).isZero();
        // 无 FILE → file_access 全 0
        assertThat(stats.get("file_access_count").mean()).isZero();
    }

    @Test
    void emptyAccProducesEmptyStats() {
        assertThat(new BehaviorMetricsAcc().stats()).isEmpty();
    }

    @Test
    void singleBucketHasZeroStddev() {
        Instant t0 = Instant.parse("2024-01-01T01:00:00Z");
        BehaviorMetricsAcc acc = new BehaviorMetricsAcc();
        acc.add(event("e1", t0, Channel.NETWORK, "A", "1.1.1.1", 22));
        acc.add(event("e2", t0, Channel.NETWORK, "A", "1.1.1.1", 22));
        Map<String, MetricStat> stats = acc.stats();
        MetricStat ec = stats.get("event_count");
        assertThat(ec.sampleCount()).isEqualTo(1);
        assertThat(ec.mean()).isEqualTo(2.0);
        assertThat(ec.stddev()).isZero();
        assertThat(ec.latestValue()).isEqualTo(2.0);
    }
}

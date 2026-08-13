package com.dlp.flink.ueba;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 多度量分钟桶累加器：按分钟桶累计 7 个行为度量。
 *
 * <p>每事件落到所属分钟桶（eventTime/60_000），桶内累积各度量；窗口触发时对每度量从各桶取桶级值
 * 做 Welford（{@link MetricStat#of}）。度量集见 plan §#1。
 */
public class BehaviorMetricsAcc {

    /** 分钟桶 → 桶内度量累加器。 */
    public final Map<Long, MetricBucket> buckets = new HashMap<>();
    public long latestBucket = Long.MIN_VALUE;

    public void add(TelemetryEvent event) {
        if (event == null || event.timestamp() == null) {
            return;
        }
        long bucket = event.timestamp().toEpochMilli() / 60_000L;
        MetricBucket mb = buckets.computeIfAbsent(bucket, k -> new MetricBucket());
        mb.add(event);
        if (bucket >= latestBucket) {
            latestBucket = bucket;
        }
    }

    public BehaviorMetricsAcc merge(BehaviorMetricsAcc other) {
        for (Map.Entry<Long, MetricBucket> e : other.buckets.entrySet()) {
            buckets.merge(e.getKey(), e.getValue(), MetricBucket::merge);
        }
        if (other.latestBucket > latestBucket) {
            latestBucket = other.latestBucket;
        }
        return this;
    }

    /** 每度量 → 统计。桶级值：event_count=桶 count；distinct_action=桶 actionSet.size；等等。 */
    public Map<String, MetricStat> stats() {
        Map<String, MetricStat> out = new HashMap<>();
        if (buckets.isEmpty()) {
            return out;
        }
        out.put("event_count", MetricStat.of(bucketCounts(), latestBucketCount()));
        out.put("distinct_action", MetricStat.of(bucketActionSizes(), latestBucketActionSize()));
        out.put("off_hours_count", MetricStat.of(bucketOffHours(), latestBucketOffHours()));
        out.put("channel_diversity", MetricStat.of(bucketChannelSizes(), latestBucketChannelSize()));
        out.put("distinct_dst_ip", MetricStat.of(bucketDstIpSizes(), latestBucketDstIpSize()));
        out.put("distinct_dst_port", MetricStat.of(bucketDstPortSizes(), latestBucketDstPortSize()));
        out.put("file_access_count", MetricStat.of(bucketFileCounts(), latestBucketFileCount()));
        return out;
    }

    private java.util.Collection<Double> bucketCounts() {
        return buckets.values().stream().map(b -> (double) b.count).toList();
    }

    private java.util.Collection<Double> bucketActionSizes() {
        return buckets.values().stream().map(b -> (double) b.actions.size()).toList();
    }

    private java.util.Collection<Double> bucketOffHours() {
        return buckets.values().stream().map(b -> (double) b.offHours).toList();
    }

    private java.util.Collection<Double> bucketChannelSizes() {
        return buckets.values().stream().map(b -> (double) b.channels.size()).toList();
    }

    private java.util.Collection<Double> bucketDstIpSizes() {
        return buckets.values().stream().map(b -> (double) b.dstIps.size()).toList();
    }

    private java.util.Collection<Double> bucketDstPortSizes() {
        return buckets.values().stream().map(b -> (double) b.dstPorts.size()).toList();
    }

    private java.util.Collection<Double> bucketFileCounts() {
        return buckets.values().stream().map(b -> (double) b.fileCount).toList();
    }

    private double latestBucketValue(java.util.function.ToDoubleFunction<MetricBucket> f) {
        MetricBucket latest = buckets.get(latestBucket);
        return latest == null ? 0 : f.applyAsDouble(latest);
    }

    private double latestBucketCount() { return latestBucketValue(b -> b.count); }
    private double latestBucketActionSize() { return latestBucketValue(b -> b.actions.size()); }
    private double latestBucketOffHours() { return latestBucketValue(b -> b.offHours); }
    private double latestBucketChannelSize() { return latestBucketValue(b -> b.channels.size()); }
    private double latestBucketDstIpSize() { return latestBucketValue(b -> b.dstIps.size()); }
    private double latestBucketDstPortSize() { return latestBucketValue(b -> b.dstPorts.size()); }
    private double latestBucketFileCount() { return latestBucketValue(b -> b.fileCount); }

    /** 单分钟桶的度量累加器。 */
    public static class MetricBucket {
        public int count;
        public final Set<String> actions = new HashSet<>();
        public int offHours;
        public final Set<Channel> channels = new HashSet<>();
        public final Set<String> dstIps = new HashSet<>();
        public final Set<Integer> dstPorts = new HashSet<>();
        public int fileCount;

        void add(TelemetryEvent event) {
            count++;
            Object action = event.payload() == null ? null : event.payload().get("action");
            if (action != null) {
                actions.add(String.valueOf(action));
            }
            if (isOffHours(event.timestamp())) {
                offHours++;
            }
            channels.add(event.channel());
            if (event.channel() == Channel.NETWORK && event.payload() != null) {
                Object dstIp = event.payload().get("dst_ip");
                if (dstIp != null) {
                    dstIps.add(String.valueOf(dstIp));
                }
                Object dstPort = event.payload().get("dst_port");
                if (dstPort != null) {
                    try {
                        dstPorts.add(Integer.parseInt(String.valueOf(dstPort)));
                    } catch (NumberFormatException ignored) {
                        // 跳过非整数端口
                    }
                }
            }
            if (event.channel() == Channel.FILE) {
                fileCount++;
            }
        }

        MetricBucket merge(MetricBucket other) {
            count += other.count;
            actions.addAll(other.actions);
            offHours += other.offHours;
            channels.addAll(other.channels);
            dstIps.addAll(other.dstIps);
            dstPorts.addAll(other.dstPorts);
            fileCount += other.fileCount;
            return this;
        }

        /** 非工作时段：小时 ∉ [9,18] 或周末（Asia/Shanghai）。 */
        private static boolean isOffHours(Instant ts) {
            ZonedDateTime z = ts.atZone(ZoneId.of("Asia/Shanghai"));
            int day = z.getDayOfWeek().getValue();
            if (day >= 6) {
                return true;
            }
            int h = z.getHour();
            return h < 9 || h >= 18;
        }
    }
}

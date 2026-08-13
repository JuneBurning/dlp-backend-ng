package com.dlp.flink.ueba;

import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.PeerDeviationUpdate;
import org.apache.flink.streaming.api.functions.windowing.ProcessWindowFunction;
import org.apache.flink.streaming.api.windowing.windows.TimeWindow;
import org.apache.flink.util.Collector;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 群体偏离窗口函数：cohort（tenant+type+metric）窗口内收集各成员均值，求群体 mean/stddev，
 * 对每个成员算 z 偏离，产 {@link PeerDeviationUpdate}。
 *
 * <p>成员数 &lt; 2（stddev=0）时不产偏离。
 */
public class PeerDeviationWindowFunction
        extends ProcessWindowFunction<EntityMetricMean, PeerDeviationUpdate, String, TimeWindow> {

    @Override
    public void process(String cohortKey,
                        ProcessWindowFunction<EntityMetricMean, PeerDeviationUpdate, String, TimeWindow>.Context ctx,
                        Iterable<EntityMetricMean> elements, Collector<PeerDeviationUpdate> out) {
        String[] parts = cohortKey.split(String.valueOf(UebaKeys.SEP), 3);
        if (parts.length < 3) {
            return;
        }
        String tenantId = parts[0];
        EntityType type;
        try {
            type = EntityType.fromCode(parts[1]);
        } catch (IllegalArgumentException e) {
            return;
        }
        String metric = parts[2];
        Instant windowEnd = Instant.ofEpochMilli(ctx.window().getEnd());

        List<EntityMetricMean> members = new ArrayList<>();
        elements.forEach(members::add);
        if (members.size() < 2) {
            return; // 群体规模 <2 无法算标准差
        }
        // Welford over member means
        double mean = 0, m2 = 0;
        int k = 0;
        for (EntityMetricMean m : members) {
            k++;
            double delta = m.mean() - mean;
            mean += delta / k;
            m2 += delta * (m.mean() - mean);
        }
        double cohortStddev = k > 1 ? Math.sqrt(m2 / (k - 1)) : 0;
        if (cohortStddev <= 0) {
            return;
        }
        for (EntityMetricMean m : members) {
            double z = Math.abs(m.mean() - mean) / cohortStddev;
            out.collect(new PeerDeviationUpdate(tenantId, type, m.entityId(), metric,
                    mean, cohortStddev, m.mean(), z, windowEnd));
        }
    }
}

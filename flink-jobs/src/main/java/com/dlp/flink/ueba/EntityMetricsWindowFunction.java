package com.dlp.flink.ueba;

import com.dlp.platform.common.enums.EntityType;
import org.apache.flink.streaming.api.functions.windowing.ProcessWindowFunction;
import org.apache.flink.streaming.api.windowing.windows.TimeWindow;
import org.apache.flink.util.Collector;

import java.time.Instant;
import java.util.Map;

/**
 * 给多度量聚合结果补全实体键/窗口，产出 {@link EntityMetrics}。
 *
 * <p>与 {@link BehaviorMetricsAggregateFunction} 配套用于
 * {@code window.aggregate(aggFn, thisWindowFn)} 两参形式。
 */
public class EntityMetricsWindowFunction
        extends ProcessWindowFunction<Map<String, MetricStat>, EntityMetrics, String, TimeWindow> {

    @Override
    public void process(String key,
                        ProcessWindowFunction<Map<String, MetricStat>, EntityMetrics, String, TimeWindow>.Context ctx,
                        Iterable<Map<String, MetricStat>> elements, Collector<EntityMetrics> out) {
        Map<String, MetricStat> stats = elements.iterator().hasNext() ? elements.iterator().next() : null;
        if (stats == null || stats.isEmpty()) {
            return;
        }
        String[] parts = UebaKeys.parseEntityKey(key);
        if (parts.length < 3) {
            return;
        }
        EntityType type;
        try {
            type = EntityType.fromCode(parts[1]);
        } catch (IllegalArgumentException e) {
            return;
        }
        out.collect(new EntityMetrics(parts[0], type, parts[2],
                Instant.ofEpochMilli(ctx.window().getEnd()), stats));
    }
}

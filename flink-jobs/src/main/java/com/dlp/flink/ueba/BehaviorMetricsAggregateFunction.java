package com.dlp.flink.ueba;

import com.dlp.platform.common.model.TelemetryEvent;
import org.apache.flink.api.common.functions.AggregateFunction;

import java.util.Map;

/**
 * 多度量聚合函数：TelemetryEvent → Map&lt;metric, MetricStat&gt;。
 *
 * <p>聚合输出仅为度量统计 map；实体键/窗口上下文由配套 {@link EntityMetricsWindowFunction} 补全。
 */
public class BehaviorMetricsAggregateFunction
        implements AggregateFunction<TelemetryEvent, BehaviorMetricsAcc, Map<String, MetricStat>> {

    @Override
    public BehaviorMetricsAcc createAccumulator() {
        return new BehaviorMetricsAcc();
    }

    @Override
    public BehaviorMetricsAcc add(TelemetryEvent event, BehaviorMetricsAcc acc) {
        acc.add(event);
        return acc;
    }

    @Override
    public Map<String, MetricStat> getResult(BehaviorMetricsAcc acc) {
        return acc.stats();
    }

    @Override
    public BehaviorMetricsAcc merge(BehaviorMetricsAcc a, BehaviorMetricsAcc b) {
        return a.merge(b);
    }
}

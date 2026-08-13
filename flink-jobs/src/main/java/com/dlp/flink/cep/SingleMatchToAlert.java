package com.dlp.flink.cep;

import org.apache.flink.cep.functions.PatternProcessFunction;
import org.apache.flink.util.Collector;

import java.util.List;
import java.util.Map;

/**
 * 单事件匹配→Alert 映射（移植自 secbrain {@code UtilsPatternProcessFunction}）。
 *
 * <p>CEP 模式通常是 {@code Pattern.begin("e").where(...).times(n).within(...)}，匹配 Map 含键 "e"。
 * 取首个匹配事件，交 builder 转 {@link com.dlp.platform.common.model.Alert}。
 * builder 用 {@link SerializableFunction}（Flink 算子图需整体 Serializable）。
 *
 * @param <IN> CEP 事件类型
 */
public class SingleMatchToAlert<IN> extends PatternProcessFunction<IN, com.dlp.platform.common.model.Alert> {

    private final SerializableFunction<IN, com.dlp.platform.common.model.Alert> builder;

    public SingleMatchToAlert(SerializableFunction<IN, com.dlp.platform.common.model.Alert> builder) {
        this.builder = builder;
    }

    @Override
    public void processMatch(Map<String, List<IN>> match, PatternProcessFunction.Context ctx,
                             Collector<com.dlp.platform.common.model.Alert> out) {
        for (Map.Entry<String, List<IN>> entry : match.entrySet()) {
            List<IN> events = entry.getValue();
            if (events == null || events.isEmpty()) {
                continue;
            }
            com.dlp.platform.common.model.Alert alert = builder.apply(events.get(0));
            if (alert != null) {
                out.collect(alert);
            }
        }
    }
}

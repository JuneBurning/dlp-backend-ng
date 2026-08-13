package com.dlp.flink.test;

import org.apache.flink.streaming.api.functions.sink.SinkFunction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 测试用收集 sink（legacy {@link SinkFunction}）。
 *
 * <p>MiniCluster 在进程内执行，算子线程写入类级静态集合，测试侧读取。每个测试前调 {@link #reset()}。
 */
public class CollectSink<T> implements SinkFunction<T> {

    private static final List<Object> COLLECTED = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void invoke(T value, Context context) {
        COLLECTED.add(value);
    }

    /** 取已收集值（拷贝）。 */
    @SuppressWarnings("unchecked")
    public static <T> List<T> values() {
        return (List<T>) new ArrayList<>(COLLECTED);
    }

    /** 清空（测试前调用）。 */
    public static void reset() {
        COLLECTED.clear();
    }
}

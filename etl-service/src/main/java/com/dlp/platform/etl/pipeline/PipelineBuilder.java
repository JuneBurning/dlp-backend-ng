package com.dlp.platform.etl.pipeline;

import java.util.ArrayList;
import java.util.List;

/**
 * 责任链构造器（借签 secbrain data-etl {@code PipelineBuilder}）。
 * {@code add} 收集 stage，{@code build} 经 {@code setNext} 串成单向链，返回链头。
 *
 * @param <T> 数据载体类型
 */
public class PipelineBuilder<T> {

    private final List<PipelineBase<? extends T>> stages = new ArrayList<>();

    public PipelineBuilder<T> add(PipelineBase<? extends T> stage) {
        if (stage != null) {
            stages.add(stage);
        }
        return this;
    }

    public PipelineBase<T> build() {
        if (stages.isEmpty()) {
            throw new IllegalStateException("PipelineBuilder 没有 stage");
        }
        @SuppressWarnings("unchecked")
        PipelineBase<T>[] a = stages.toArray(new PipelineBase[0]);
        PipelineBase<T> p = a[0];
        for (int i = 1; i < a.length; i++) {
            p.setNext(a[i]);
            p = a[i];
        }
        p.setNext(null);
        return a[0];
    }
}

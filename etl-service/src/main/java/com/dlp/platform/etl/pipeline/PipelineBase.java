package com.dlp.platform.etl.pipeline;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 责任链 stage 抽象基类（借签 secbrain data-etl {@code PipelineBase}）。
 * 持有 {@code next} 引用；{@link #forward} 调 {@code next.process(t)}；{@link #logCostTime} 记录耗时。
 * SLF4J（平台约定，非 Log4j2）。
 *
 * @param <T> 数据载体类型
 */
public abstract class PipelineBase<T> implements Pipeline<T> {

    private static final Logger log = LoggerFactory.getLogger(PipelineBase.class);

    protected final String name;
    private Pipeline<? super T> next;

    protected PipelineBase(String name) {
        this.name = name;
    }

    public void setNext(Pipeline<? super T> next) {
        this.next = next;
    }

    @Override
    public abstract void process(T t);

    @Override
    public final void forward(T t) {
        if (next != null) {
            next.process(t);
        }
    }

    @Override
    public String toString() {
        return (next != null) ? name + "->" + next : name;
    }

    protected void logCostTime(String pipelineName, long startTime) {
        log.debug("[Pipeline] {} cost {} ms", pipelineName, System.currentTimeMillis() - startTime);
    }
}

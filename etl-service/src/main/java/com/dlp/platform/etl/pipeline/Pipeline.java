package com.dlp.platform.etl.pipeline;

/**
 * 责任链 pipeline 接口（借签 secbrain data-etl）。
 * <p>
 * {@code process} 处理并改载体后调 {@link #forward} 触发下一 stage。
 *
 * @param <T> 贯穿链路的数据载体类型
 */
public interface Pipeline<T> {

    /** 处理载体（可能改写载体并触发下游）。 */
    void process(T t);

    /** 触发下一 stage 处理同一载体。 */
    void forward(T t);
}

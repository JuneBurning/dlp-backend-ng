package com.dlp.flink.cep;

import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;

/**
 * CEP 模块统一注册接口（移植自 secbrain {@code CepModuleInterface}）。
 *
 * <p>实现类用 {@link com.dlp.flink.cep.annotation.CepModule} 标注，提供 public 无参构造。
 * 在 {@code registerCEP} 内部把检测拓扑挂到 {@code env}：通常从 Kafka raw-events-* 取流、
 * 构造 Flink CEP {@code Pattern} 或窗口聚合、命中产 {@link com.dlp.platform.common.model.Alert} 汇到 alert-events。
 */
public interface CepModuleInterface {

    void registerCEP(StreamExecutionEnvironment env, String jobName);
}

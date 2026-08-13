package com.dlp.flink.cep;

import java.io.Serializable;
import java.util.function.Function;

/**
 * 可序列化函数（{@link Function} + {@link Serializable}）。
 *
 * <p>Flink 算子图需整体 Serializable；用此接口声明的 lambda 自动可序列化，
 * 避免 CEP {@link SingleMatchToAlert} 等 process function 持有不可序列化 lambda
 * 导致作业提交时序列化失败（生产检测器同样路径，故此修复一并覆盖）。
 */
@FunctionalInterface
public interface SerializableFunction<T, R> extends Function<T, R>, Serializable {
}

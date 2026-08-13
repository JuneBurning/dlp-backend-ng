package com.dlp.flink.cep.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标注一个 CEP 检测模块（移植自 secbrain {@code @CepModule}）。
 *
 * <p>被标注的类需实现 {@link com.dlp.flink.cep.CepModuleInterface} 并提供无参构造。
 * {@link CepModulesManager#initAllCepModules} 扫描指定包下所有 {@code @CepModule} 类，
 * 实例化后调用 {@code registerCEP(env, jobName)} 把检测拓扑挂到 Flink 流上。
 *
 * <p>运行期实例由反射创建（无参构造），模块内部自行从 Kafka source 取流、构 Pattern、汇到 alert-events。
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface CepModule {
}

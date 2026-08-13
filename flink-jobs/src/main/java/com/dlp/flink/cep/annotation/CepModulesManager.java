package com.dlp.flink.cep.annotation;

import com.dlp.flink.cep.CepModuleInterface;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Set;

/**
 * CEP 模块管理器（移植自 secbrain {@code CepModulesManager}）。
 *
 * <p>扫描指定包下所有 {@link CepModule} 注解类，实例化后调用 {@code registerCEP(env, jobName)}，
 * 把检测拓扑挂到 Flink 流。模块自身负责取 Kafka raw-events-* 流、构 Pattern、命中产 Alert。
 */
public final class CepModulesManager {

    private static final Logger log = LoggerFactory.getLogger(CepModulesManager.class);

    public static void initAllCepModules(StreamExecutionEnvironment env, String jobName, String pkgName) {
        Set<Class<?>> classes = CepModulesUtils.scanAnnotated(pkgName, CepModule.class);
        log.info("包 {} 下发现 {} 个 @CepModule 类", pkgName, classes.size());
        List<CepModuleInterface> modules = CepModulesUtils.instantiate(classes);
        for (CepModuleInterface module : modules) {
            try {
                log.info("注册 CEP 模块: {}", module.getClass().getName());
                module.registerCEP(env, jobName);
            } catch (Exception e) {
                log.error("CEP 模块注册失败 {}: {}", module.getClass().getName(), e.getMessage(), e);
            }
        }
    }

    private CepModulesManager() {
    }
}

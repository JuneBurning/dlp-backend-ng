package com.dlp.flink.env;

import com.dlp.flink.cep.annotation.CepModulesManager;
import org.apache.flink.streaming.api.environment.CheckpointConfig;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 安全流处理环境（移植自 secbrain {@code FlinkSecurityEngine}）。
 *
 * <p>关键差异：脱离 local 嵌入模式。本类只构造 {@link StreamExecutionEnvironment} 与作业拓扑，
 * 不在 driver JVM 内拉起 LocalEnvironment。部署方式为经 REST 提交到 Flink session 集群：
 * {@code flink run -m flink-jobmanager:8081 ...}，由 CLI 注入 ContextEnvironment（远端执行），
 * {@code getExecutionEnvironment()} 在该上下文下返回的是远端提交器而非 LocalEnvironment。
 *
 * <p>Checkpoint：30s 周期 + RETAIN_ON_CANCELLATION + 容错，对应 stream-processor Req 18。
 */
public class SecurityStreamEnvironment {

    private static final Logger log = LoggerFactory.getLogger(SecurityStreamEnvironment.class);

    private final String jobName;
    private final StreamExecutionEnvironment env;

    public SecurityStreamEnvironment(String jobName) {
        this.jobName = jobName;
        this.env = StreamExecutionEnvironment.getExecutionEnvironment();
        this.env.getConfig().setLatencyTrackingInterval(10_000L);
        com.dlp.flink.FlinkTypeConfig.configure(this.env); // record 类型走 Kryo JavaSerializer
        configureCheckpoint();
    }

    private void configureCheckpoint() {
        env.enableCheckpointing(30_000L);
        CheckpointConfig cc = env.getCheckpointConfig();
        cc.enableExternalizedCheckpoints(CheckpointConfig.ExternalizedCheckpointCleanup.RETAIN_ON_CANCELLATION);
        cc.setCheckpointTimeout(60_000L);
        cc.setTolerableCheckpointFailureNumber(3);
        cc.setMinPauseBetweenCheckpoints(5_000L);
    }

    public StreamExecutionEnvironment env() {
        return env;
    }

    public String jobName() {
        return jobName;
    }

    /** 扫描给定包下所有 {@code @CepModule} 类，实例化并调用 registerCEP(env, jobName)。 */
    public void registerModules(List<String> packageNames) {
        for (String pkg : packageNames) {
            log.info("注册 CEP 模块包: {}", pkg);
            CepModulesManager.initAllCepModules(env, jobName, pkg);
        }
    }

    public void registerModule(String packageName) {
        registerModules(List.of(packageName));
    }

    /** 执行作业（远端集群；若直接 main 运行将抛以提示勿用 local）。 */
    public void execute() {
        try {
            log.info("提交 Flink 作业到执行环境: {}", jobName);
            env.execute(jobName);
        } catch (Exception e) {
            log.error("Flink 作业执行失败: {}", jobName, e);
            throw new IllegalStateException("Flink 作业执行失败: " + jobName, e);
        }
    }
}

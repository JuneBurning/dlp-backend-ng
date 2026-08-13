package com.dlp.flink;

import com.dlp.flink.env.SecurityStreamEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * flink-jobs 作业入口。
 *
 * <p>提交方式（脱离 local 嵌入模式，经 REST 提交到 Flink session 集群）：
 * <pre>
 *   flink run -m flink-jobmanager:8081 \
 *     -c com.dlp.flink.FlinkJobsBootstrap \
 *     -p 8 /opt/flink-jobs/flink-jobs.jar
 * </pre>
 * {@link SecurityStreamEnvironment#execute} 在 {@code flink run} 上下文下返回远端提交器（非 LocalEnvironment）。
 *
 * <p>扫描 {@code com.dlp.flink} 包下全部 {@code @CepModule}（网络 4 检测器 + 规则引擎 + UEBA 基线聚合），
 * 实例化后注册到 Flink 流，随后执行。
 */
public class FlinkJobsBootstrap {

    private static final Logger log = LoggerFactory.getLogger(FlinkJobsBootstrap.class);

    public static void main(String[] args) {
        log.info("启动 flink-jobs：CEP 安全检测 + UEBA 基线聚合");
        SecurityStreamEnvironment env = new SecurityStreamEnvironment("dlp-flink-jobs");
        env.registerModule("com.dlp.flink");
        env.execute();
    }
}

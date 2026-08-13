package com.dlp.platform.stream;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 流处理配套服务（检测已迁移至 flink-jobs，本服务不再做检测/降级）。
 *
 * <p>本服务职责：
 * <ul>
 *   <li>raw 事件 at-least-once 持久化到事件存储（{@code RawEventConsumer}），失败走死信队列指数退避重试（{@code DlqRetryProcessor}）；</li>
 *   <li>派生写入：图谱边（{@code GraphBuilder}）、时序点（{@code TimeSeriesBuilder}）、向量索引（{@code VectorIndexer}）；</li>
 *   <li>告警→playbook 触发（{@code AlertPlaybookTrigger}）。</li>
 * </ul>
 * 实时策略匹配 / CEP 检测 / UEBA 基线由 flink-jobs（Flink session 集群，REST 提交）承担。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class StreamProcessorApplication {

    public static void main(String[] args) {
        SpringApplication.run(StreamProcessorApplication.class, args);
    }
}

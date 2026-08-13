package com.dlp.platform.etl;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * 多源外部数据接入 ETL 服务。
 * <p>
 * 借鉴 secbrain data-etl 的责任链 pipeline 骨架（{@code Pipeline}/{@code PipelineBase}/{@code PipelineBuilder}
 * + 可变数据载体 + 入口 handler/source），业务适配本平台：
 * 外部源（SIEM/syslog/file/Kafka/HTTP）→ parse/normalize/enrich/validate → {@code EventBus.publish(rawEvents(channel))}。
 * stream-processor 的 RawEventConsumer 订阅 raw-events-* 持久化；flink-jobs 订阅做 CEP 检测/UEBA 基线，零改动消费。
 * <p>
 * 注意：{@code @EnableScheduling} 不放 Application，放 {@code EtlSchedulingConfig}（gated，
 * 测试置 {@code dlp.etl.scheduling-enabled=false} 关闭后台调度避免与 @DataJpaTest 竞态）。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EntityScan("com.dlp.platform.etl.repository")
@EnableJpaRepositories("com.dlp.platform.etl.repository")
public class EtlServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(EtlServiceApplication.class, args);
    }
}

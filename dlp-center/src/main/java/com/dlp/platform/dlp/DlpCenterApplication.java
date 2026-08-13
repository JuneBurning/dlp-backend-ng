package com.dlp.platform.dlp;

import com.dlp.platform.ingest.IngestGatewayApplication;
import com.dlp.platform.stream.StreamProcessorApplication;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * DLP 核心服务域（dlp-center）= 合并运行时。
 * 单 JVM 装载 ingest + stream + dlp 三模块，共享一个 InMemoryEventBus/AlertStore/EventSink/
 * GraphStore/TimeSeriesStore/ObjectStore/VectorStore + H2——使 in-memory 管线跨模块真跑
 *（agent→ingest→bus→检测→AlertStore 全在同一个 JVM 内）。
 *
 * 显式 @ComponentScan 覆盖 @SpringBootApplication 元注解的扫描，纳入 ingest/stream/common；
 * excludeFilters 排除 ingest/stream 的 @SpringBootApplication 主类（防被当 @Configuration 重复扫描）。
 */
@SpringBootApplication
@ConfigurationPropertiesScan(basePackages = {
        "com.dlp.platform.dlp",
        "com.dlp.platform.ingest",
        "com.dlp.platform.stream"
})
@EnableScheduling
@EntityScan(basePackages = {"com.dlp.platform.dlp.dlpapi.repository", "com.dlp.platform.ingest.registry"})
@EnableJpaRepositories(basePackages = {"com.dlp.platform.dlp.dlpapi.repository", "com.dlp.platform.ingest.registry"})
@ComponentScan(
        basePackages = {
                "com.dlp.platform.dlp",
                "com.dlp.platform.ingest",
                "com.dlp.platform.stream",
                "com.dlp.platform.common"
        },
        excludeFilters = {
                @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                        classes = {IngestGatewayApplication.class, StreamProcessorApplication.class})
        }
)
public class DlpCenterApplication {

    public static void main(String[] args) {
        SpringApplication.run(DlpCenterApplication.class, args);
    }
}

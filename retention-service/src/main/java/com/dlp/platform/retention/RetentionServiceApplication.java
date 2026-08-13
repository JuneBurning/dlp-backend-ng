package com.dlp.platform.retention;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 数据保留与冷热分层调度服务。 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EntityScan("com.dlp.platform.retention.repository")
@EnableJpaRepositories("com.dlp.platform.retention.repository")
@EnableScheduling
public class RetentionServiceApplication {
    public static void main(String[] args) { SpringApplication.run(RetentionServiceApplication.class, args); }
}

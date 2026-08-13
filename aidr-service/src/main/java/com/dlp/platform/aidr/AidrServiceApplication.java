package com.dlp.platform.aidr;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** AIDR / AI 安全服务域。 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class AidrServiceApplication {
    public static void main(String[] args) { SpringApplication.run(AidrServiceApplication.class, args); }
}

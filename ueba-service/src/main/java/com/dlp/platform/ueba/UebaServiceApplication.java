package com.dlp.platform.ueba;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** UEBA 行为分析服务域。 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class UebaServiceApplication {
    public static void main(String[] args) { SpringApplication.run(UebaServiceApplication.class, args); }
}

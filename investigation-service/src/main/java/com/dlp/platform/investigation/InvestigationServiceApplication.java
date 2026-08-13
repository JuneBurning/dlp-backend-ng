package com.dlp.platform.investigation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** 调查/狩猎服务域。 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class InvestigationServiceApplication {
    public static void main(String[] args) { SpringApplication.run(InvestigationServiceApplication.class, args); }
}

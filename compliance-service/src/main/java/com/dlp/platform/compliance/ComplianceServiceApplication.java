package com.dlp.platform.compliance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** 合规/报表服务域。@EnableScheduling 由 ReportSchedulingConfig 按属性激活（测试可禁用）。 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EntityScan("com.dlp.platform.compliance.report.repository")
@EnableJpaRepositories("com.dlp.platform.compliance.report.repository")
public class ComplianceServiceApplication {
    public static void main(String[] args) { SpringApplication.run(ComplianceServiceApplication.class, args); }
}

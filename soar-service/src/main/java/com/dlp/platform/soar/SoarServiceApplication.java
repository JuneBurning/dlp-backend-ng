package com.dlp.platform.soar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * SOAR 编排响应服务域。接入真实中间件：
 * - PostgreSQL（SoarStore playbook/action/integration/job，dlp.soar.store.provider=jpa）
 * - Redis（trigger 幂等，dlp.soar.idempotency.provider=redis）
 * - Kafka（EventBus playbook-triggers，dlp.bus.provider=kafka）
 * 缺省回落内存实现（测试）。WorkflowEngine 暂为内存同步实现（Temporal 工作流引擎为后续专项）。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EntityScan(basePackages = "com.dlp.platform.soar.repository")
@EnableJpaRepositories(basePackages = "com.dlp.platform.soar.repository")
public class SoarServiceApplication {
    public static void main(String[] args) { SpringApplication.run(SoarServiceApplication.class, args); }
}

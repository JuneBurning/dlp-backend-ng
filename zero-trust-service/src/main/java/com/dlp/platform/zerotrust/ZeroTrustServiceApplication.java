package com.dlp.platform.zerotrust;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * 零信任服务域。接入真实中间件：
 * - PostgreSQL（SegmentStore 网段配置，dlp.zerotrust.segment.provider=jpa）
 * - Redis（SessionStore 信任会话缓存，dlp.zerotrust.session.provider=redis）
 * - Kafka（EventBus 信任事件，dlp.bus.provider=kafka）
 * 缺省回落内存实现（测试）。platform-common 的 EventBus/TenantGuard 经其 AutoConfiguration 自动装载。
 */
@SpringBootApplication
@EntityScan(basePackages = "com.dlp.platform.zerotrust.repository")
@EnableJpaRepositories(basePackages = "com.dlp.platform.zerotrust.repository")
public class ZeroTrustServiceApplication {
    public static void main(String[] args) { SpringApplication.run(ZeroTrustServiceApplication.class, args); }
}

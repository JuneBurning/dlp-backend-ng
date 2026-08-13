package com.dlp.platform.etl.scheduler;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbc.JdbcLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;

/**
 * 启用 @Scheduled + ShedLock 分布式锁（仿 compliance-service {@code ReportSchedulingConfig}）。
 * 激活：{@code dlp.etl.scheduling-enabled=true}（缺省）；测试置 false 禁用后台调度避免竞态。
 * ShedLock（JdbcLockProvider，PG shedlock 表）保证多实例部署时同一调度周期仅一个实例执行 @SchedulerLock 方法。
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT5M")
@ConditionalOnProperty(prefix = "dlp.etl", name = "scheduling-enabled", havingValue = "true", matchIfMissing = true)
public class EtlSchedulingConfig {

    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcLockProvider(dataSource);
    }
}

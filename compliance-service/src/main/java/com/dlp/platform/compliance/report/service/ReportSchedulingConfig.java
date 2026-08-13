package com.dlp.platform.compliance.report.service;

import net.javacrumbs.shedlock.provider.jdbc.JdbcLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;

/**
 * 启用 @Scheduled + ShedLock 分布式锁（报表生成 worker + 订阅调度器）。
 * 激活：{@code dlp.reports.scheduling-enabled=true}（缺省）；测试置 false 禁用后台调度避免与 @DataJpaTest 竞态。
 * ShedLock（JdbcLockProvider，PG shedlock 表）保证多实例部署时同一调度周期仅一个实例执行 @SchedulerLock 方法。
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT5M")
@ConditionalOnProperty(prefix = "dlp.reports", name = "scheduling-enabled", havingValue = "true", matchIfMissing = true)
public class ReportSchedulingConfig {

    @Bean
    public net.javacrumbs.shedlock.core.LockProvider lockProvider(DataSource dataSource) {
        return new JdbcLockProvider(dataSource);
    }
}

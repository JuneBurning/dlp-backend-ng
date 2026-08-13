package com.dlp.platform.retention.scheduler;

import com.dlp.platform.common.retention.MigrationJobStore;
import com.dlp.platform.common.retention.MigrationRetryProcessor;
import com.dlp.platform.common.retention.RetentionService;
import com.dlp.platform.retention.repository.RetentionConfigStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 保留与冷热分层调度器（Req 16.1–16.5）。
 * 周期性（默认 30s）按租户配置执行：清理超期记录 + 热→温迁移 + 温→冷迁移；
 * 迁移失败入重试队列，24h 内最多 3 次重试。
 */
@Component
public class RetentionScheduler {

    private static final Logger log = LoggerFactory.getLogger(RetentionScheduler.class);

    private final RetentionService retentionService;
    private final MigrationRetryProcessor retryProcessor;
    private final MigrationJobStore jobStore;
    private final RetentionConfigStore configStore;

    public RetentionScheduler(RetentionService retentionService, MigrationRetryProcessor retryProcessor,
                              MigrationJobStore jobStore, RetentionConfigStore configStore) {
        this.retentionService = retentionService;
        this.retryProcessor = retryProcessor;
        this.jobStore = jobStore;
        this.configStore = configStore;
    }

    /** 清理与分层迁移周期（Req 16.2/16.3/16.4）。 */
    @Scheduled(fixedDelayString = "${dlp.retention.purge-fixed-delay-ms:30000}")
    public void runPurgeCycle() {
        Instant now = Instant.now();
        for (RetentionConfigStore.RetentionConfig cfg : configStore.all()) {
            try {
                retentionService.purge(cfg.tenantId(), cfg.retentionDays());
            } catch (Exception e) {
                log.warn("清理失败 tenantId={}: {}", cfg.tenantId(), e.getMessage());
            }
            tryMigrate(cfg, "warm");
            tryMigrate(cfg, "cold");
        }
        // 处理失败的迁移任务重试
        retryProcessor.processDue(now, job -> {
            try {
                if ("warm".equals(job.kind())) {
                    return retentionService.migrateToWarm(job.tenantId(), job.hotDays()) >= 0;
                }
                return retentionService.migrateToCold(job.tenantId(), job.hotDays(), job.warmDays()) >= 0;
            } catch (Exception e) {
                return false;
            }
        });
    }

    private void tryMigrate(RetentionConfigStore.RetentionConfig cfg, String kind) {
        try {
            if ("warm".equals(kind)) {
                retentionService.migrateToWarm(cfg.tenantId(), cfg.hotDays());
            } else {
                retentionService.migrateToCold(cfg.tenantId(), cfg.hotDays(), cfg.warmDays());
            }
        } catch (Exception e) {
            log.warn("迁移失败入重试队列 tenantId={} kind={}: {}", cfg.tenantId(), kind, e.getMessage());
            retryProcessor.createJob(cfg.tenantId(), kind, cfg.hotDays(), cfg.warmDays());
        }
    }

    /** 供测试/监控：待处理迁移任务数。 */
    public long pendingJobs() {
        return jobStore.count();
    }
}

package com.dlp.platform.retention.scheduler;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.retention.MigrationJobStore;
import com.dlp.platform.common.retention.MigrationRetryProcessor;
import com.dlp.platform.common.retention.RetentionService;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.retention.repository.InMemoryRetentionConfigStore;
import com.dlp.platform.retention.repository.RetentionConfigStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 保留与冷热分层调度器测试（Req 16.2/16.3/16.5）。
 */
class RetentionSchedulerTest {

    private InMemoryEventStore store;
    private RetentionService retentionService;
    private MigrationJobStore jobStore;
    private MigrationRetryProcessor retryProcessor;
    private RetentionConfigStore configStore;
    private RetentionScheduler scheduler;

    @BeforeEach
    void setup() {
        store = new InMemoryEventStore();
        retentionService = new RetentionService(store);
        jobStore = new MigrationJobStore();
        InMemorySecurityAuditAlerter alerter = new InMemorySecurityAuditAlerter();
        retryProcessor = new MigrationRetryProcessor(jobStore, alerter, 0);
        configStore = new InMemoryRetentionConfigStore();
        scheduler = new RetentionScheduler(retentionService, retryProcessor, jobStore, configStore);
    }

    private void event(String id, int daysAgo) {
        store.persist(new TelemetryEvent(id, "t1", Channel.FILE, Instant.now().minus(daysAgo, ChronoUnit.DAYS),
                new TelemetryEvent.EventSource("a", "h", "u", "ip"), Map.of(), Map.of()));
    }

    @Test
    void runPurgeCycle_purgesExpiredAndMigratesToWarm() {
        event("e1", 10); // 超过 retention(5) → 清理
        event("e2", 3);  // 超过 hot(2) → 迁移到温层
        configStore.register(new RetentionConfigStore.RetentionConfig("t1", 5, 2, 30));

        scheduler.runPurgeCycle();

        assertThat(store.count("t1")).isEqualTo(1); // e1 被清理
        assertThat(retentionService.tierOf("t1", "e2")).isEqualTo("warm");
    }

    @Test
    void migrationFailure_enqueuesRetryAndRecovers() {
        event("e2", 3);
        configStore.register(new RetentionConfigStore.RetentionConfig("t1", 3650, 2, 30));

        // 迁移持续失败 → 入重试队列
        store.setMigrationFailing(true);
        scheduler.runPurgeCycle();
        assertThat(scheduler.pendingJobs()).isGreaterThan(0);

        // 恢复后重试成功 → 任务移除
        store.setMigrationFailing(false);
        scheduler.runPurgeCycle();
        assertThat(scheduler.pendingJobs()).isZero();
        assertThat(retentionService.tierOf("t1", "e2")).isEqualTo("warm");
    }
}

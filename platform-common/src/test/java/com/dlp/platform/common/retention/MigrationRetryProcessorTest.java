package com.dlp.platform.common.retention;

import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 分层迁移重试测试（Req 16.5：24h 内最多 3 次重试，耗尽保留当前层并告警）。
 */
class MigrationRetryProcessorTest {

    @Test
    void retrySucceedsWithinAttempts_jobRemoved() {
        MigrationJobStore store = new MigrationJobStore();
        InMemorySecurityAuditAlerter alerter = new InMemorySecurityAuditAlerter();
        MigrationRetryProcessor processor = new MigrationRetryProcessor(store, alerter, 0);

        // 第一次重试即成功
        processor.createJob("t1", "warm", 7, null);
        int processed = processor.processDue(Instant.now(), job -> true);
        assertThat(processed).isEqualTo(1);
        assertThat(store.count()).isZero(); // 成功后移除
    }

    @Test
    void retryExhausted_keepsJobAndAlerts() {
        MigrationJobStore store = new MigrationJobStore();
        InMemorySecurityAuditAlerter alerter = new InMemorySecurityAuditAlerter();
        MigrationRetryProcessor processor = new MigrationRetryProcessor(store, alerter, 0);

        processor.createJob("t1", "cold", 7, 30);
        AtomicInteger calls = new AtomicInteger(0);
        Instant now = Instant.now();
        // 重试始终失败 → 3 次后耗尽
        processor.processDue(now, job -> { calls.incrementAndGet(); return false; });
        processor.processDue(now, job -> { calls.incrementAndGet(); return false; });
        processor.processDue(now, job -> { calls.incrementAndGet(); return false; });
        // 第 4 次：任务已耗尽（attempts=3，nextAttemptAt=null），dueNow 不再返回 → 不再处理
        processor.processDue(now, job -> { calls.incrementAndGet(); return false; });

        assertThat(calls.get()).isEqualTo(3);            // 最多重试 3 次
        assertThat(store.count()).isEqualTo(1);          // 耗尽后保留任务（不丢弃）
        assertThat(alerter.count()).isEqualTo(1);        // 触发持久化失败告警
    }
}

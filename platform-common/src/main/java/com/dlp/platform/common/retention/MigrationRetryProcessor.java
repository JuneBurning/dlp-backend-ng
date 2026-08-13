package com.dlp.platform.common.retention;

import com.dlp.platform.common.tenant.SecurityAuditAlerter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Function;

/**
 * 分层迁移重试处理器（Req 16.5）。24h 内最多重试 3 次；耗尽后保留当前层、记录错误并告警。
 * 抽象接缝：内存实现为默认兜底；调用方传入 retryFn 执行实际迁移（返回 true=成功）。
 */
public class MigrationRetryProcessor {

    private static final Logger log = LoggerFactory.getLogger(MigrationRetryProcessor.class);
    private static final int MAX_ATTEMPTS = 3;

    private final MigrationJobStore jobStore;
    private final SecurityAuditAlerter alerter;
    private final long retryDelayMs;

    public MigrationRetryProcessor(MigrationJobStore jobStore, SecurityAuditAlerter alerter, long retryDelayMs) {
        this.jobStore = jobStore;
        this.alerter = alerter;
        this.retryDelayMs = retryDelayMs;
    }

    /** 创建一个迁移任务（迁移失败时入队）。 */
    public String createJob(String tenantId, String kind, Integer hotDays, Integer warmDays) {
        MigrationJob job = new MigrationJob(UUID.randomUUID().toString(), tenantId, kind, hotDays, warmDays,
                0, Instant.now(), Instant.now(), "initial failure");
        jobStore.enqueue(job);
        return job.jobId();
    }

    /**
     * 处理所有到期迁移任务。retryFn 返回 true 视为迁移成功。
     * 返回本次处理的任务数。
     */
    public int processDue(Instant now, Function<MigrationJob, Boolean> retryFn) {
        int processed = 0;
        for (MigrationJob job : jobStore.dueNow(now)) {
            if (job.attempts() >= MAX_ATTEMPTS) {
                continue; // 已耗尽：保留任务不再重试（Req 16.5：耗尽后保留当前层）
            }
            processed++;
            int attempt = job.attempts() + 1;
            try {
                if (Boolean.TRUE.equals(retryFn.apply(job))) {
                    jobStore.remove(job.jobId());
                    log.info("迁移重试成功 jobId={}", job.jobId());
                    continue;
                }
            } catch (Exception e) {
                // 迁移仍失败
            }
            if (attempt >= MAX_ATTEMPTS) {
                // 耗尽：保留当前层、记录错误、告警（不丢弃）
                jobStore.update(new MigrationJob(job.jobId(), job.tenantId(), job.kind(), job.hotDays(),
                        job.warmDays(), attempt, null, job.firstAttemptAt(),
                        "迁移失败，已耗尽 " + attempt + " 次重试"));
                alerter.alertPersistenceFailure(job.tenantId(), job.jobId(),
                        "分层迁移耗尽重试，保留当前层");
                log.warn("迁移耗尽重试 jobId={} attempts={}", job.jobId(), attempt);
            } else {
                jobStore.update(new MigrationJob(job.jobId(), job.tenantId(), job.kind(), job.hotDays(),
                        job.warmDays(), attempt, now.plusMillis(retryDelayMs), job.firstAttemptAt(),
                        "retry " + attempt + " failed"));
            }
        }
        return processed;
    }
}

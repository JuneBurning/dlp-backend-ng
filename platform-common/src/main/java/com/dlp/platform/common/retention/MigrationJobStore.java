package com.dlp.platform.common.retention;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 分层迁移任务存储（内存兜底，Req 16.5）。
 */
public class MigrationJobStore {

    private final ConcurrentHashMap<String, MigrationJob> jobs = new ConcurrentHashMap<>();

    public void enqueue(MigrationJob job) {
        jobs.put(job.jobId(), job);
    }

    public List<MigrationJob> dueNow(Instant now) {
        return jobs.values().stream()
                .filter(j -> j.nextAttemptAt() == null || !j.nextAttemptAt().isAfter(now))
                .toList();
    }

    public void update(MigrationJob job) {
        jobs.put(job.jobId(), job);
    }

    public void remove(String jobId) {
        jobs.remove(jobId);
    }

    public List<MigrationJob> all() {
        return List.copyOf(jobs.values());
    }

    public long count() {
        return jobs.size();
    }

    public void clear() {
        jobs.clear();
    }
}

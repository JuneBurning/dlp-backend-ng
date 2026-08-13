package com.dlp.platform.audit.repository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版导出任务存储（默认兜底）。创建异步导出任务并返回任务标识（Req 3.5）。
 * 激活：{@code dlp.audit.export-store=inmem}（缺省）。
 */
@Component
@ConditionalOnMissingBean(ExportJobStore.class)
@ConditionalOnProperty(prefix = "dlp.audit", name = "export-store", havingValue = "inmem", matchIfMissing = true)
public class InMemoryExportJobStore implements ExportJobStore {

    private final Map<String, ExportJob> jobs = new ConcurrentHashMap<>();

    @Override
    public String create(String tenantId, String channel) {
        String id = UUID.randomUUID().toString();
        jobs.put(id, new ExportJob(id, tenantId, channel, "pending", Instant.now()));
        return id;
    }

    @Override
    public Optional<ExportJob> get(String jobId) {
        return Optional.ofNullable(jobs.get(jobId));
    }

    /** 测试便利：清空。 */
    public void clear() {
        jobs.clear();
    }
}

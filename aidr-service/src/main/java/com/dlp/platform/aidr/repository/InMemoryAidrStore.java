package com.dlp.platform.aidr.repository;

import com.dlp.platform.aidr.domain.AccessLog;
import com.dlp.platform.aidr.domain.AiApp;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存版 AIDR 存储（默认兜底）。AI 应用 + 访问日志，按 tenantId 隔离。
 * 激活：{@code dlp.aidr.store=inmem}（缺省）。
 */
@Component
@ConditionalOnMissingBean(AidrStore.class)
@ConditionalOnProperty(prefix = "dlp.aidr", name = "store", havingValue = "inmem", matchIfMissing = true)
public class InMemoryAidrStore implements AidrStore {

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<AiApp>> apps = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CopyOnWriteArrayList<AccessLog>> logs = new ConcurrentHashMap<>();

    @Override
    public void putApp(AiApp app) {
        apps.computeIfAbsent(app.tenantId(), t -> new CopyOnWriteArrayList<>()).add(app);
    }

    @Override
    public List<AiApp> findApps(String tenantId) {
        return List.copyOf(apps.getOrDefault(tenantId, new CopyOnWriteArrayList<>()));
    }

    @Override
    public void putLog(AccessLog log) {
        logs.computeIfAbsent(log.tenantId(), t -> new CopyOnWriteArrayList<>()).add(log);
    }

    @Override
    public List<AccessLog> findLogs(String tenantId) {
        return List.copyOf(logs.getOrDefault(tenantId, new CopyOnWriteArrayList<>()));
    }

    /** 测试便利：清空。 */
    public void clear() {
        apps.clear();
        logs.clear();
    }
}

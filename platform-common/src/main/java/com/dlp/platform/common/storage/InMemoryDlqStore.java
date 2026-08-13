package com.dlp.platform.common.storage;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 内存版死信队列。默认兜底实现（无 Kafka DLQ 环境与测试用）。
 * 条目按 id 索引；dueNow 返回已到重试时间且未耗尽的条目；markExhausted 移入最终失败集合（不丢弃）。
 */
public class InMemoryDlqStore implements DlqStore {

    private final ConcurrentHashMap<String, DlqEntry> entries = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, DlqEntry> exhausted = new ConcurrentHashMap<>();

    @Override
    public void enqueue(DlqEntry entry) {
        entries.put(entry.id(), entry);
    }

    @Override
    public List<DlqEntry> dueNow(Instant now) {
        return entries.values().stream()
                .filter(e -> e.nextAttemptAt() == null || !e.nextAttemptAt().isAfter(now))
                .collect(Collectors.toList());
    }

    @Override
    public void update(DlqEntry entry) {
        entries.put(entry.id(), entry);
    }

    @Override
    public void remove(String id) {
        entries.remove(id);
    }

    @Override
    public void markExhausted(DlqEntry entry) {
        entries.remove(entry.id());
        exhausted.put(entry.id(), entry);
    }

    @Override
    public List<DlqEntry> all() {
        return List.copyOf(entries.values());
    }

    @Override
    public long count() {
        return entries.size();
    }

    @Override
    public long exhaustedCount() {
        return exhausted.size();
    }

    public List<DlqEntry> exhausted() {
        return List.copyOf(exhausted.values());
    }

    public void clear() {
        entries.clear();
        exhausted.clear();
    }
}

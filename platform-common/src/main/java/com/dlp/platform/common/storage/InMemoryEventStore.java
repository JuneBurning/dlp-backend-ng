package com.dlp.platform.common.storage;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.model.TelemetryEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存版事件存储。同时实现 EventSink（写入，at-least-once）与 EventSearchStore（检索）。
 * 默认兜底实现（无 ES/ClickHouse 环境与测试用）。按 tenantId 隔离。
 */
public class InMemoryEventStore implements EventSink, EventSearchStore, RetentionStore {

    private static final Logger log = LoggerFactory.getLogger(InMemoryEventStore.class);

    private final List<TelemetryEvent> events = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<String, TelemetryEvent> byId = new ConcurrentHashMap<>();
    /** 记录分层标记：tenantId:eventId → tier（hot/warm/cold），默认 hot。 */
    private final ConcurrentHashMap<String, String> tierByKey = new ConcurrentHashMap<>();
    /** 供测试：模拟迁移失败（验证重试路径）。 */
    private volatile boolean migrationFailing = false;

    public void setMigrationFailing(boolean failing) {
        this.migrationFailing = failing;
    }

    /** 供测试：模拟存储故障（persist 持续失败）以验证 DLQ 重试/告警路径。 */
    private volatile boolean failing = false;

    public void setFailing(boolean failing) {
        this.failing = failing;
    }

    @Override
    public boolean persist(TelemetryEvent event) {
        TenantIdValidator.requireNonBlank(event.tenantId());
        if (failing) {
            log.warn("事件存储模拟故障，persist 失败 eventId={}", event.eventId());
            return false;
        }
        events.add(event);
        byId.put(eventKey(event.tenantId(), event.eventId()), event);
        tierByKey.putIfAbsent(eventKey(event.tenantId(), event.eventId()), "hot");
        return true;
    }

    @Override
    public Page<TelemetryEvent> search(String tenantId, EventQuery query, PageRequest page) {
        List<TelemetryEvent> filtered = events.stream()
                .filter(e -> e.tenantId().equals(tenantId))
                .filter(e -> query.channel() == null || e.channel() == query.channel())
                .filter(e -> query.from() == null || !e.timestamp().isBefore(query.from()))
                .filter(e -> query.to() == null || !e.timestamp().isAfter(query.to()))
                .filter(e -> query.text() == null || query.text().isBlank() || containsText(e, query.text()))
                .sorted(Comparator.comparing(TelemetryEvent::timestamp).reversed())
                .toList();
        long total = filtered.size();
        List<TelemetryEvent> pageData = filtered.stream()
                .skip(page.offset())
                .limit(page.getSize())
                .toList();
        return Page.of(pageData, total, page);
    }

    @Override
    public Optional<TelemetryEvent> findById(String tenantId, String eventId) {
        return Optional.ofNullable(byId.get(eventKey(tenantId, eventId)));
    }

    public long count(String tenantId) {
        return events.stream().filter(e -> e.tenantId().equals(tenantId)).count();
    }

    @Override
    public long purgeOlderThan(String tenantId, java.time.Instant cutoff) {
        var toRemove = events.stream()
                .filter(e -> e.tenantId().equals(tenantId) && e.timestamp().isBefore(cutoff))
                .toList();
        toRemove.forEach(e -> {
            events.remove(e);
            byId.remove(eventKey(e.tenantId(), e.eventId()));
        });
        return toRemove.size();
    }

    @Override
    public long countOlderThan(String tenantId, java.time.Instant cutoff) {
        return events.stream()
                .filter(e -> e.tenantId().equals(tenantId) && e.timestamp().isBefore(cutoff))
                .count();
    }

    @Override
    public long migrateOlderThan(String tenantId, java.time.Instant cutoff, String targetTier) {
        if (migrationFailing) {
            throw new IllegalStateException("迁移失败（模拟），保留当前层");
        }
        long count = 0;
        for (TelemetryEvent e : events) {
            if (e.tenantId().equals(tenantId) && e.timestamp().isBefore(cutoff)) {
                tierByKey.put(eventKey(e.tenantId(), e.eventId()), targetTier);
                count++;
            }
        }
        return count;
    }

    @Override
    public String tierOf(String tenantId, String eventId) {
        return tierByKey.getOrDefault(eventKey(tenantId, eventId), "hot");
    }

    @Override
    public long countByTier(String tenantId, String tier) {
        return tierByKey.entrySet().stream()
                .filter(en -> en.getKey().startsWith(tenantId + ":") && en.getValue().equals(tier))
                .count();
    }

    public void clear() {
        events.clear();
        byId.clear();
        tierByKey.clear();
        failing = false;
        migrationFailing = false;
    }

    private static String eventKey(String tenantId, String eventId) {
        return tenantId + ":" + eventId;
    }

    private boolean containsText(TelemetryEvent e, String text) {
        String lower = text.toLowerCase();
        if (e.source() != null
                && (containsLower(e.source().host(), lower) || containsLower(e.source().user(), lower)
                || containsLower(e.source().ip(), lower) || containsLower(e.source().agentId(), lower))) {
            return true;
        }
        for (var entry : e.payload().entrySet()) {
            if (containsLower(String.valueOf(entry.getKey()), lower)
                    || containsLower(String.valueOf(entry.getValue()), lower)) {
                return true;
            }
        }
        for (var entry : e.labels().entrySet()) {
            if (containsLower(String.valueOf(entry.getKey()), lower)
                    || containsLower(String.valueOf(entry.getValue()), lower)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsLower(String value, String lower) {
        return value != null && value.toLowerCase().contains(lower);
    }
}

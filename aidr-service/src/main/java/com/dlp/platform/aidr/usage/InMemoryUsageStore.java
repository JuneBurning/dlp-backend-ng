package com.dlp.platform.aidr.usage;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存版用量统计存储（默认兜底）。激活：{@code dlp.aidr.usage-store=inmem}（缺省）。
 */
@Component
@ConditionalOnMissingBean(AidrUsageStore.class)
@ConditionalOnProperty(prefix = "dlp.aidr", name = "usage-store", havingValue = "inmem", matchIfMissing = true)
public class InMemoryUsageStore implements AidrUsageStore {

    private final List<UsageEvent> events = new CopyOnWriteArrayList<>();

    @Override
    public void record(UsageEvent event) {
        events.add(event);
    }

    @Override
    public UsageStats aggregate(String tenantId, Instant from, Instant to) {
        long total = 0, blocked = 0, risk = 0;
        java.util.Set<String> users = new java.util.HashSet<>();
        Instant upper = to == null ? Instant.now() : to;
        for (UsageEvent e : events) {
            if (!e.tenantId().equals(tenantId)) {
                continue;
            }
            if (from != null && e.timestamp().isBefore(from)) {
                continue;
            }
            if (e.timestamp().isAfter(upper)) {
                continue;
            }
            total++;
            if (e.blocked()) {
                blocked++;
            }
            if (e.highRisk()) {
                risk++;
            }
            if (e.user() != null && !e.user().isBlank()) {
                users.add(e.user());
            }
        }
        return new UsageStats(total, blocked, risk, users.size());
    }

    /** 测试便利：清空。 */
    public void clear() {
        events.clear();
    }
}

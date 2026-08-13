package com.dlp.platform.aidr.usage;

import com.dlp.platform.common.tenant.TenantGuard;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * AIDR 用量统计服务（design.md §3.10 用量统计）。记录 AI 应用交互事件并聚合统计。
 */
@Service
public class UsageStatsService {

    private final AidrUsageStore store;
    private final TenantGuard guard;

    public UsageStatsService(AidrUsageStore store, TenantGuard guard) {
        this.store = store;
        this.guard = guard;
    }

    /** 记录一次用量事件。 */
    public void record(UsageRecordRequest req) {
        String tenantId = guard.currentTenantId();
        store.record(new UsageEvent(tenantId, req.appId(), req.user(),
                req.blocked(), req.highRisk(), Instant.now()));
    }

    /** 聚合 [from,to] 区间用量统计（to=null→至今）。 */
    public UsageStats aggregate(Instant from, Instant to) {
        String tenantId = guard.currentTenantId();
        return store.aggregate(tenantId, from, to);
    }
}

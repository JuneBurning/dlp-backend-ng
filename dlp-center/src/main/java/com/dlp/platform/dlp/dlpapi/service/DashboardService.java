package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.storage.DimensionTrendBucket;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.storage.TrendBucket;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DashboardApi.AlertDistributionItem;
import com.dlp.platform.dlp.dlpapi.api.DashboardApi.AlertTrendItem;
import com.dlp.platform.dlp.dlpapi.api.DashboardApi.DashboardStats;
import com.dlp.platform.dlp.dlpapi.api.DashboardApi.SystemHealth;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.IncidentEntity;
import com.dlp.platform.dlp.dlpapi.repository.IncidentJpaRepository;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 仪表盘服务（对接 /dlp/dashboard/*）。
 * 趋势/分布走 {@link TimeSeriesStore}（ClickHouse 抽象，检测告警由 stream-processor 经
 * EventBus→TimeSeriesBuilder 实时写入）；统计卡片走 JPA 计数 + AgentRegistry。
 * dev/测试下 stream 未运行时由 {@link TimeSeriesAlertBackfiller} 从 dlp_alerts 回填 TimeSeriesStore。
 */
@Service
public class DashboardService {

    private static final String SERIES_ALERTS = "alerts";

    private final AlertService alertService;
    private final IncidentJpaRepository incidentRepo;
    private final AgentRegistry agentRegistry;
    private final TimeSeriesStore timeSeriesStore;
    private final TimeSeriesAlertBackfiller backfiller;
    private final TenantGuard guard;

    public DashboardService(AlertService alertService, IncidentJpaRepository incidentRepo,
                            AgentRegistry agentRegistry, TimeSeriesStore timeSeriesStore,
                            TimeSeriesAlertBackfiller backfiller, TenantGuard guard) {
        this.alertService = alertService;
        this.incidentRepo = incidentRepo;
        this.agentRegistry = agentRegistry;
        this.timeSeriesStore = timeSeriesStore;
        this.backfiller = backfiller;
        this.guard = guard;
    }

    public DashboardStats stats() {
        String tenantId = guard.currentTenantId();
        ensure(tenantId);
        List<IncidentEntity> incidents = incidentRepo.findByTenantId(tenantId);

        // criticalAlerts 走 TimeSeriesStore 维度聚合（critical 计数）；兜底 dlp_alerts。
        Map<String, Long> bySeverity = safeCountByDimension(tenantId, "severity", null, null);
        long criticalAlerts = bySeverity.getOrDefault("critical", 0L);
        if (criticalAlerts == 0) {
            criticalAlerts = alertService.allForTenant().stream()
                    .filter(a -> "critical".equalsIgnoreCase(a.getSeverity())).count();
        }

        long activeIncidents = incidents.stream()
                .filter(i -> "open".equalsIgnoreCase(i.getStatus())
                        || "investigating".equalsIgnoreCase(i.getStatus())).count();

        List<AgentSummary> agents = agentRegistry.list(tenantId);
        long total = agents.size();
        long online = agents.stream().filter(a -> "online".equalsIgnoreCase(a.status())).count();
        long offline = total - online;

        return new DashboardStats(criticalAlerts, 0, activeIncidents, 0, 0, 0, total, offline);
    }

    public List<AlertTrendItem> alertTrend(Integer days) {
        int n = days == null || days <= 0 ? 7 : Math.min(90, days);
        String tenantId = guard.currentTenantId();
        ensure(tenantId);
        ZoneId zone = ZoneId.of("UTC");
        LocalDate today = LocalDate.now(zone);
        Instant from = today.minusDays(n).atStartOfDay(zone).toInstant();
        Instant to = today.plusDays(1).atStartOfDay(zone).toInstant();

        // 按天×severity 二维聚合（TimeSeriesStore.trendByDimension）
        List<DimensionTrendBucket> buckets = safeTrendByDimension(tenantId, "severity", from, to,
                TrendBucket.Granularity.DAY);
        // index: date -> {critical, medium}
        Map<String, long[]> byDate = new LinkedHashMap<>();
        for (DimensionTrendBucket b : buckets) {
            String date = b.bucketStart().atZone(zone).toLocalDate().toString();
            long[] arr = byDate.computeIfAbsent(date, k -> new long[]{0, 0});
            if ("critical".equalsIgnoreCase(b.dimension())) {
                arr[0] += b.count();
            } else if ("medium".equalsIgnoreCase(b.dimension())) {
                arr[1] += b.count();
            }
        }
        // 兜底：TimeSeriesStore 为空时从 dlp_alerts 派生（保证 dev 无中间件也能展示）
        if (buckets.isEmpty()) {
            for (AlertEntity a : alertService.allForTenant()) {
                if (a.getTime() == null) continue;
                LocalDate d = a.getTime().atZone(zone).toLocalDate();
                if (d.isBefore(today.minusDays(n)) || d.isAfter(today)) continue;
                long[] arr = byDate.computeIfAbsent(d.toString(), k -> new long[]{0, 0});
                if ("critical".equalsIgnoreCase(a.getSeverity())) arr[0]++;
                else if ("medium".equalsIgnoreCase(a.getSeverity())) arr[1]++;
            }
        }

        List<AlertTrendItem> items = new ArrayList<>(n);
        for (int i = n - 1; i >= 0; i--) {
            String date = today.minusDays(i).toString();
            long[] arr = byDate.getOrDefault(date, new long[]{0, 0});
            items.add(new AlertTrendItem(date, arr[0], arr[1]));
        }
        return items;
    }

    public List<AlertDistributionItem> alertDistribution() {
        String tenantId = guard.currentTenantId();
        ensure(tenantId);
        Map<String, Long> bySeverity = safeCountByDimension(tenantId, "severity", null, null);
        long total = bySeverity.values().stream().mapToLong(Long::longValue).sum();
        // 兜底
        if (total == 0) {
            for (AlertEntity a : alertService.allForTenant()) {
                String key = a.getSeverity() == null ? "low" : a.getSeverity().toLowerCase();
                bySeverity.merge(key, 1L, Long::sum);
            }
            total = bySeverity.values().stream().mapToLong(Long::longValue).sum();
        }
        List<AlertDistributionItem> items = new ArrayList<>();
        for (String s : List.of("critical", "high", "medium", "low")) {
            long count = bySeverity.getOrDefault(s, 0L);
            double percent = total == 0 ? 0 : Math.round(count * 10000.0 / total) / 100.0;
            items.add(new AlertDistributionItem(s, count, percent));
        }
        return items;
    }

    public SystemHealth systemHealth() {
        String tenantId = guard.currentTenantId();
        List<AgentSummary> agents = agentRegistry.list(tenantId);
        long total = agents.size();
        long online = agents.stream().filter(a -> "online".equalsIgnoreCase(a.status())).count();
        double rate = total == 0 ? 100.0 : Math.round(online * 10000.0 / total) / 100.0;
        // ruleEngineLoad / aiInferenceLatency 暂无真实指标源，返回 0（无负载）
        return new SystemHealth(rate, 0, 0);
    }

    // ---- helpers ----

    private void ensure(String tenantId) {
        backfiller.ensurePopulated(tenantId);
    }

    /** 安全调用：ClickHouse 不可用时降级为空（由调用方走 dlp_alerts 兜底）。 */
    private Map<String, Long> safeCountByDimension(String tenantId, String dim, Instant from, Instant to) {
        try {
            return timeSeriesStore.countByDimension(tenantId, SERIES_ALERTS, dim, from, to);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private List<DimensionTrendBucket> safeTrendByDimension(String tenantId, String dim, Instant from, Instant to,
                                                           TrendBucket.Granularity bucket) {
        try {
            return timeSeriesStore.trendByDimension(tenantId, SERIES_ALERTS, dim, from, to, bucket);
        } catch (Exception e) {
            return List.of();
        }
    }
}

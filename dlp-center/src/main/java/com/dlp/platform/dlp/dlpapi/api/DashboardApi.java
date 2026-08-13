package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * 仪表盘 DTO（对接 apps/web-antd/src/api/dlp/dashboard.ts + types.ts 的 DashboardStats/AlertTrendItem）。
 * 趋势/分布走 TimeSeriesStore(ClickHouse) 抽象；统计卡片走 JPA 计数 + AgentRegistry。
 */
public final class DashboardApi {

    private DashboardApi() {
    }

    public record DashboardStats(
            long criticalAlerts, long criticalAlertsChange, long activeIncidents,
            long activeIncidentsChange, long aiBlocked, long aiBlockedChange,
            long protectedEndpoints, long offlineEndpoints
    ) {
    }

    public record AlertTrendItem(String date, long critical, long medium) {
    }

    public record AlertDistributionItem(String category, long count, double percent) {
    }

    public record SystemHealth(double agentOnlineRate, double ruleEngineLoad, double aiInferenceLatency) {
    }
}

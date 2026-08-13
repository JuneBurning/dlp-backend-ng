package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.DashboardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 仪表盘控制器（对接 apps/web-antd/src/api/dlp/dashboard.ts，4 端点）。
 * 统计卡片 = JPA 计数 + AgentRegistry；趋势/分布 = dlp_alerts 聚合（真实持久化数据）。
 */
@RestController
@RequestMapping("/api/dlp/dashboard")
public class DashboardController {

    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<DashboardApi.DashboardStats> stats() {
        return ApiResult.ok(service.stats());
    }

    @GetMapping("/alert-trend")
    public ApiResult<List<DashboardApi.AlertTrendItem>> alertTrend(@RequestParam(required = false) Integer days) {
        return ApiResult.ok(service.alertTrend(days));
    }

    @GetMapping("/alert-distribution")
    public ApiResult<List<DashboardApi.AlertDistributionItem>> alertDistribution() {
        return ApiResult.ok(service.alertDistribution());
    }

    @GetMapping("/health")
    public ApiResult<DashboardApi.SystemHealth> health() {
        return ApiResult.ok(service.systemHealth());
    }
}

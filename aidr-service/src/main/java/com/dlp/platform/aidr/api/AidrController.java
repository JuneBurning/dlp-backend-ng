package com.dlp.platform.aidr.api;

import com.dlp.platform.aidr.domain.AiApp;
import com.dlp.platform.aidr.service.AidrService;
import com.dlp.platform.aidr.api.AccessLogIngestRequest;
import com.dlp.platform.aidr.usage.UsageRecordRequest;
import com.dlp.platform.aidr.usage.UsageStats;
import com.dlp.platform.aidr.usage.UsageStatsService;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.storage.VectorHit;
import com.dlp.platform.aidr.domain.AccessLog;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * AIDR REST 接口。
 * - GET  /api/aidr/apps           AI 应用清单（Req 10.1/10.2）
 * - POST /api/aidr/logs/query     访问日志查询（Req 10.3/10.4）
 * - POST /api/aidr/logs           摄取访问日志（对接管道：落库+记用量，design §3.10）
 * - POST /api/aidr/semantic       语义检索（Req 10.5/10.6）
 * - POST /api/aidr/usage          记录用量事件（design.md §3.10 用量统计）
 * - GET  /api/aidr/usage-stats    用量统计聚合（?from&to ISO-8601）
 */
@RestController
@RequestMapping("/api/aidr")
public class AidrController {

    private final AidrService service;
    private final UsageStatsService usageStatsService;

    public AidrController(AidrService service, UsageStatsService usageStatsService) {
        this.service = service;
        this.usageStatsService = usageStatsService;
    }

    @GetMapping("/apps")
    public List<AiApp> apps() {
        return service.listAiApps();
    }

    @PostMapping("/logs/query")
    public Page<AccessLog> logs(@RequestBody AccessLogQueryRequest request) {
        return service.queryAccessLogs(request);
    }

    @PostMapping("/logs")
    public java.util.Map<String, Object> ingestLog(@RequestBody AccessLogIngestRequest request) {
        String logId = service.ingestAccessLog(request);
        usageStatsService.record(new UsageRecordRequest(
                request.appId(), request.user(), request.blocked(), request.highRisk()));
        return java.util.Map.of("logId", logId);
    }

    @PostMapping("/semantic")
    public List<VectorHit> semantic(@Valid @RequestBody SemanticSearchRequest request) {
        return service.semanticSearch(request);
    }

    @PostMapping("/usage")
    public void recordUsage(@RequestBody UsageRecordRequest request) {
        usageStatsService.record(request);
    }

    @GetMapping("/usage-stats")
    UsageStats usageStats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return usageStatsService.aggregate(from, to);
    }
}

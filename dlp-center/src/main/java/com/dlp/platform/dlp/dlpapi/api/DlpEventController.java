package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.DlpEventService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * DLP 事件控制器（对接 apps/web-antd/src/api/dlp/dlp-events.ts + ai-evidence-analysis.ts，7+2 端点）。
 * 事件源 = AlertStore（ES 抽象）；工作台证据 = ObjectStore；AI 证据 = VectorStore。
 */
@RestController
@RequestMapping("/api/dlp/events")
public class DlpEventController {

    private final DlpEventService service;

    public DlpEventController(DlpEventService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<DlpEventApi.DlpEventListResponse> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String channel) {
        return ApiResult.ok(service.list(page, pageSize, keyword, severity, status, channel));
    }

    @GetMapping("/{id}")
    public ApiResult<DlpEventApi.DlpEvent> detail(@PathVariable String id) {
        return ApiResult.ok(service.detail(id));
    }

    @PutMapping("/{id}")
    public ApiResult<Map<String, Object>> update(@PathVariable String id,
                                                  @RequestBody DlpEventApi.DlpEventActionPayload payload) {
        return ApiResult.ok(service.update(id, payload));
    }

    @PostMapping("/batch")
    public ApiResult<Map<String, Object>> batch(@RequestBody DlpEventApi.DlpEventBatchPayload payload) {
        return ApiResult.ok(service.batch(payload));
    }

    @PostMapping("/batch-action")
    public ApiResult<DlpEventApi.DlpBatchActionResult> batchAction(@RequestBody DlpEventApi.DlpBatchActionPayload payload) {
        return ApiResult.ok(service.batchAction(payload));
    }

    @GetMapping("/{eventId}/workbench")
    public ApiResult<DlpEventApi.InvestigationWorkbench> workbench(@PathVariable String eventId) {
        return ApiResult.ok(service.workbench(eventId));
    }

    @PostMapping("/{eventId}/close")
    public ApiResult<DlpEventApi.DlpEventCloseResult> close(@PathVariable String eventId,
                                                            @RequestBody DlpEventApi.DlpEventClosePayload payload) {
        return ApiResult.ok(service.close(eventId, payload));
    }

    @GetMapping("/{eventId}/ai-evidence-analysis")
    public ApiResult<DlpEventApi.DlpAiEvidenceAnalysisResponse> aiEvidence(@PathVariable String eventId) {
        return ApiResult.ok(service.aiEvidenceAnalysis(eventId));
    }

    @PostMapping("/{eventId}/ai-evidence-analysis/recommendation")
    public ApiResult<Map<String, Object>> applyRecommendation(@PathVariable String eventId,
                                                              @RequestBody DlpEventApi.DlpAiEvidenceRecommendationPayload payload) {
        return ApiResult.ok(service.aiEvidenceRecommendation(eventId, payload));
    }
}

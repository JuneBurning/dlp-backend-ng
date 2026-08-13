package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.SensitiveScanService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * DLP 敏感扫描控制器（对接 apps/web-antd/src/api/dlp/sensitive-scan.ts，15 端点含 SSE）。
 * 任务/发现 = JPA；证据 = ObjectStore；血缘 = GraphStore；状态变更 = EventBus；SSE = SseEmitter。
 */
@RestController
@RequestMapping("/api/dlp/sensitive-scan")
public class SensitiveScanController {

    private final SensitiveScanService service;

    public SensitiveScanController(SensitiveScanService service) {
        this.service = service;
    }

    @GetMapping("/tasks")
    public ApiResult<SensitiveScanApi.PageResult<SensitiveScanApi.SensitiveScanTask>> tasks(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String status) {
        return ApiResult.ok(service.tasks(keyword, pageNum, pageSize, status));
    }

    @PostMapping("/tasks")
    public ApiResult<SensitiveScanApi.SensitiveScanTask> create(@RequestBody SensitiveScanApi.CreateSensitiveScanTaskPayload payload) {
        return ApiResult.ok(service.create(payload));
    }

    @GetMapping("/tasks/{id}")
    public ApiResult<SensitiveScanApi.SensitiveScanTask> detail(@PathVariable String id) {
        return ApiResult.ok(service.detail(id));
    }

    @GetMapping("/tasks/{id}/targets")
    public ApiResult<List<SensitiveScanApi.SensitiveScanTargetProgress>> targets(@PathVariable String id) {
        return ApiResult.ok(service.targets(id));
    }

    @GetMapping("/tasks/{id}/findings")
    public ApiResult<SensitiveScanApi.PageResult<SensitiveScanApi.SensitiveScanFinding>> findings(
            @PathVariable String id,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.findings(id, keyword, severity, pageNum, pageSize));
    }

    @GetMapping("/tasks/{id}/events")
    public ApiResult<List<Map<String, Object>>> events(@PathVariable String id) {
        return ApiResult.ok(service.events(id));
    }

    @GetMapping("/findings/library")
    public ApiResult<SensitiveScanApi.PageResult<SensitiveScanApi.ScanResultRecord>> library(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String dataSource,
            @RequestParam(required = false) Double minConfidence,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.library(keyword, level, status, dataSource, minConfidence, pageNum, pageSize));
    }

    @GetMapping("/findings/library/summary")
    public ApiResult<SensitiveScanApi.ScanResultLibrarySummary> librarySummary() {
        return ApiResult.ok(service.librarySummary());
    }

    @PostMapping("/tasks/{id}/start")
    public ApiResult<SensitiveScanApi.SensitiveScanTask> start(@PathVariable String id) {
        return ApiResult.ok(service.start(id));
    }

    @PostMapping("/tasks/{id}/pause")
    public ApiResult<SensitiveScanApi.SensitiveScanTask> pause(@PathVariable String id) {
        return ApiResult.ok(service.pause(id));
    }

    @PostMapping("/tasks/{id}/resume")
    public ApiResult<SensitiveScanApi.SensitiveScanTask> resume(@PathVariable String id) {
        return ApiResult.ok(service.resume(id));
    }

    @PostMapping("/tasks/{id}/cancel")
    public ApiResult<SensitiveScanApi.SensitiveScanTask> cancel(@PathVariable String id) {
        return ApiResult.ok(service.cancel(id));
    }

    @GetMapping(value = "/tasks/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable String id) {
        // SSE：EventSource 经网关缓冲式转发，立即发 connected + task_updated 两事件后 complete
        SseEmitter emitter = new SseEmitter(0L);
        List<SensitiveScanApi.SensitiveScanStreamEvent> events = service.streamEvents(id);
        try {
            for (SensitiveScanApi.SensitiveScanStreamEvent e : events) {
                emitter.send(SseEmitter.event().name(e.type()).data(e, MediaType.APPLICATION_JSON));
            }
            emitter.complete();
        } catch (IOException ex) {
            emitter.completeWithError(ex);
        }
        return emitter;
    }

    @GetMapping("/findings/{findingId}/insight")
    public ApiResult<SensitiveScanApi.FindingInsightDetail> insight(@PathVariable String findingId) {
        return ApiResult.ok(service.findingInsight(findingId));
    }

    @PostMapping("/findings/{findingId}/remediation")
    public ApiResult<SensitiveScanApi.FindingRemediationResult> remediation(
            @PathVariable String findingId, @RequestBody Map<String, String> body) {
        String actionId = body == null ? null : body.get("actionId");
        return ApiResult.ok(service.findingRemediation(findingId, actionId));
    }
}

package com.dlp.platform.dlp.api;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.LineageGraph;
import com.dlp.platform.dlp.service.DlpService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * DLP 核心 REST 接口。
 * - POST /api/dlp/events/query               事件查询（Req 4.1–4.3）
 * - POST /api/dlp/events/{eventId}/handle    单事件处置（Req 4.4/4.5）
 * - POST /api/dlp/events/batch-handle        批量处置（Req 4.6/4.7）
 * - GET  /api/dlp/events/{eventId}/risk-score 风险评分（Req 4.8/4.10）
 * - GET  /api/dlp/lineage/{assetId}          数据血缘（Req 4.9）
 * - POST /api/dlp/scan                       敏感数据扫描（Req 4.11/4.12）
 */
@RestController
@RequestMapping("/api/dlp")
public class DlpController {

    private final DlpService service;

    public DlpController(DlpService service) {
        this.service = service;
    }

    @PostMapping("/events/query")
    public Page<Alert> listEvents(@RequestBody EventQueryRequest request) {
        return service.listEvents(request);
    }

    @PostMapping("/events/{eventId}/handle")
    public HandleResult handle(@PathVariable String eventId, @Valid @RequestBody HandleEventRequest request) {
        return service.handleEvent(eventId, request);
    }

    @PostMapping("/events/batch-handle")
    public BatchResult batchHandle(@Valid @RequestBody BatchHandleRequest request) {
        return service.batchHandle(request);
    }

    @GetMapping("/events/{eventId}/risk-score")
    public RiskScore riskScore(@PathVariable String eventId) {
        return service.getRiskScore(eventId);
    }

    @GetMapping("/lineage/{assetId}")
    public LineageGraph lineage(@PathVariable String assetId) {
        return service.getDataLineage(assetId);
    }

    @PostMapping("/scan")
    public ScanResult scan(@Valid @RequestBody ScanRequest request) {
        return service.scanSensitiveData(request);
    }
}

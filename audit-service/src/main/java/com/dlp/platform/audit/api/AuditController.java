package com.dlp.platform.audit.api;

import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.audit.service.AuditService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审计 REST 接口。
 * - POST /api/audit/query                       通道审计查询（Req 3.1/3.2）
 * - GET  /api/audit/events/{eventId}/recording   屏幕录屏引用（Req 3.3/3.4）
 * - POST /api/audit/export                      异步导出（Req 3.5/3.6）
 */
@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditService service;

    public AuditController(AuditService service) {
        this.service = service;
    }

    @PostMapping("/query")
    public com.dlp.platform.common.api.Page<TelemetryEvent> query(@Valid @RequestBody AuditQueryRequest request) {
        return service.query(request);
    }

    @GetMapping("/events/{eventId}/recording")
    public ScreenRecordingRef recording(@PathVariable String eventId) {
        return service.getScreenRecording(eventId);
    }

    @PostMapping("/export")
    public ExportAck export(@Valid @RequestBody ExportRequest request) {
        return service.export(request);
    }
}

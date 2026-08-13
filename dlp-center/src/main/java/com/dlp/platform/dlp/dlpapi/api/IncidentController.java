package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.IncidentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 安全事件（案件）控制器（对接 apps/web-antd/src/api/dlp/incidents.ts +
 * alerts.ts 的 createIncidentFromAlert，共 6 端点）。POST /dlp/incidents 统一建案，
 * alertIds 非空时由告警聚合建案，否则手动建案。案件 = JPA（PostgreSQL）。
 */
@RestController
@RequestMapping("/api/dlp/incidents")
public class IncidentController {

    private final IncidentService service;

    public IncidentController(IncidentService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<IncidentApi.IncidentListResult> list(
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.list(severity, status, keyword, page, pageSize));
    }

    @GetMapping("/{id}")
    public ApiResult<IncidentApi.Incident> detail(@PathVariable String id) {
        return ApiResult.ok(service.detail(id));
    }

    @PostMapping
    public ApiResult<IncidentApi.IncidentCreateResult> create(@RequestBody IncidentApi.CreateIncidentRequest req) {
        return ApiResult.ok(service.create(req));
    }

    @GetMapping("/{id}/alerts")
    public ApiResult<IncidentApi.IncidentAlertsResult> alerts(@PathVariable String id,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.alerts(id, page, pageSize));
    }

    @PostMapping("/{id}/assign")
    public ApiResult<Map<String, Object>> assign(@PathVariable String id,
                                                @RequestBody IncidentApi.AssignPayload body) {
        return ApiResult.ok(service.assign(id, body == null ? null : body.assignee()));
    }

    @PostMapping("/{id}/status")
    public ApiResult<Map<String, Object>> updateStatus(@PathVariable String id,
                                                      @RequestBody IncidentApi.UpdateStatusPayload body) {
        return ApiResult.ok(service.updateStatus(id, body == null ? null : body.status()));
    }
}

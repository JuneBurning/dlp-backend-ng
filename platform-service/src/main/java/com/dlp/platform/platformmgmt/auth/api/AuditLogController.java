package com.dlp.platform.platformmgmt.auth.api;

import com.dlp.platform.common.rbac.RequirePermission;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** 审计日志（对接前端 dlp/user-mgmt-ext.ts：/api/dlp/audit-logs、/stats、/export）。 */
@RestController
@RequestMapping("/api/dlp/audit-logs")
public class AuditLogController {

    private final AuditLogService service;

    public AuditLogController(AuditLogService service) {
        this.service = service;
    }

    @GetMapping
    @RequirePermission("audit:view")
    public ApiResult<AuditLogApi.AuditLogListResult> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            @RequestParam(required = false) String operator,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String riskLevel) {
        return ApiResult.ok(service.list(
                page == null ? 1 : page,
                pageSize == null ? 20 : pageSize,
                parse(startTime), parse(endTime), operator, operationType, result, riskLevel));
    }

    @GetMapping("/stats")
    @RequirePermission("audit:view")
    public ApiResult<AuditLogApi.AuditLogStats> stats(
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime) {
        return ApiResult.ok(service.stats(parse(startTime), parse(endTime)));
    }

    @GetMapping("/export")
    @RequirePermission("audit:export")
    public ResponseEntity<String> export(
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            @RequestParam(required = false) String operator,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String riskLevel) {
        String csv = service.exportCsv(parse(startTime), parse(endTime), operator, operationType, result, riskLevel);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv; charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=audit-logs.csv")
                .body(csv);
    }

    /** 解析 ISO-8601 时间字符串；空或非法返回 null（表示不限制）。 */
    private static Instant parse(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(s);
        } catch (Exception ex) {
            return null;
        }
    }
}

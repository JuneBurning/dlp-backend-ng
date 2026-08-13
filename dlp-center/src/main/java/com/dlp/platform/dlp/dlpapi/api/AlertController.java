package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.AlertService;
import com.dlp.platform.dlp.dlpapi.service.AlertWorkflowService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 告警控制器（对接 apps/web-antd/src/api/dlp/alerts.ts + alert-workflow.ts，共 14 端点）。
 * 两文件共享 base path /dlp/alerts，故合并到一个控制器；list/detail/status/batch 委托
 * {@link AlertService}，workbench/sla/groups/timeline/comments/assign/transfer/close 委托
 * {@link AlertWorkflowService}。告警 = JPA（PostgreSQL 分析师工作面）。
 */
@RestController
@RequestMapping("/api/dlp/alerts")
public class AlertController {

    private final AlertService alertService;
    private final AlertWorkflowService workflowService;

    public AlertController(AlertService alertService, AlertWorkflowService workflowService) {
        this.alertService = alertService;
        this.workflowService = workflowService;
    }

    // ---- alerts.ts ----

    @GetMapping
    public ApiResult<AlertApi.AlertListResult> list(
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(alertService.list(severity, status, keyword, startTime, endTime, page, pageSize));
    }

    @GetMapping("/{id}")
    public ApiResult<AlertApi.Alert> detail(@PathVariable String id) {
        return ApiResult.ok(alertService.detail(id));
    }

    @PutMapping("/{id}/status")
    public ApiResult<Map<String, Object>> updateStatus(@PathVariable String id,
                                                       @RequestBody Map<String, Object> body) {
        String status = body == null ? null : String.valueOf(body.get("status"));
        return ApiResult.ok(alertService.updateStatus(id, status));
    }

    @PostMapping("/batch")
    public ApiResult<Map<String, Object>> batch(@RequestBody AlertApi.BatchAlertsPayload payload) {
        return ApiResult.ok(alertService.batch(payload.ids(), payload.action()));
    }

    // ---- alert-workflow.ts ----

    @GetMapping("/workbench")
    public ApiResult<AlertWorkflowApi.WorkbenchData> workbench() {
        return ApiResult.ok(workflowService.workbench());
    }

    @GetMapping("/sla-stats")
    public ApiResult<AlertWorkflowApi.SlaStats> slaStats() {
        return ApiResult.ok(workflowService.slaStats());
    }

    @GetMapping("/groups")
    public ApiResult<AlertWorkflowApi.AlertGroupListResult> groups(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(workflowService.groups(status, severity, keyword, page, pageSize));
    }

    @GetMapping("/groups/{id}")
    public ApiResult<AlertWorkflowApi.AlertGroupDetail> groupDetail(@PathVariable String id) {
        return ApiResult.ok(workflowService.groupDetail(id));
    }

    @PostMapping("/{id}/assign")
    public ApiResult<Map<String, Object>> assign(@PathVariable String id,
                                                 @RequestBody AlertWorkflowApi.AssignPayload body) {
        return ApiResult.ok(workflowService.assign(id, body == null ? null : body.assignee()));
    }

    @PostMapping("/{id}/transfer")
    public ApiResult<Map<String, Object>> transfer(@PathVariable String id,
                                                  @RequestBody AlertWorkflowApi.TransferPayload body) {
        return ApiResult.ok(workflowService.transfer(id,
                body == null ? null : body.transferTo(), body == null ? null : body.reason()));
    }

    @GetMapping("/{id}/timeline")
    public ApiResult<AlertWorkflowApi.TimelineResult> timeline(@PathVariable String id) {
        return ApiResult.ok(new AlertWorkflowApi.TimelineResult(workflowService.timeline(id)));
    }

    @PostMapping("/{id}/comments")
    public ApiResult<AlertWorkflowApi.AlertComment> addComment(@PathVariable String id,
                                                             @RequestBody AlertWorkflowApi.CommentPayload body) {
        return ApiResult.ok(workflowService.addComment(id,
                body == null ? null : body.content(), body == null ? null : body.mentions()));
    }

    @PostMapping("/{id}/close")
    public ApiResult<Map<String, Object>> close(@PathVariable String id,
                                               @RequestBody AlertWorkflowApi.DisposalReport report) {
        return ApiResult.ok(workflowService.close(id, report));
    }
}

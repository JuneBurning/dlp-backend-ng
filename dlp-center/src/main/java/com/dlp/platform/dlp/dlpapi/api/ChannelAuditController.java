package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.ChannelAuditService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * DLP 通道/文件审计控制器（对接 apps/web-antd/src/api/dlp/{channel-audit,file-audit}.ts，6 端点）。
 * GET /api/dlp/audit/file       文件操作审计时间线
 * GET /api/dlp/audit/{type}     通道审计（device/email/im/network/screen）；/file 字面优先，不命中 {type}
 * 数据源 = EventSearchStore（ES）；录屏 = ObjectStore。
 */
@RestController
@RequestMapping("/api/dlp/audit")
public class ChannelAuditController {

    private final ChannelAuditService service;

    public ChannelAuditController(ChannelAuditService service) {
        this.service = service;
    }

    @GetMapping("/file")
    public ApiResult<ChannelAuditApi.FileAuditTimelineResponse> fileTimeline(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String scale) {
        return ApiResult.ok(service.fileTimeline(page, pageSize, keyword, scale));
    }

    @GetMapping("/{type}")
    public ApiResult<ChannelAuditApi.ChannelAuditListResponse> list(
            @PathVariable String type,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String risk,
            @RequestParam(required = false) String status) {
        return ApiResult.ok(service.list(type, page, pageSize, keyword, risk, status));
    }
}

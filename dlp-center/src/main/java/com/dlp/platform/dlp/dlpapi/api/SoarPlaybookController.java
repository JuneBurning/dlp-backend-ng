package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.SoarPlaybookService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * SOAR 剧本库控制器（对接 apps/web-antd/src/api/dlp/soar.ts 的 getPlaybooks，1 端点）。
 * 引擎层 /api/soar/* 仍在 soar-service；本层为前端剧本库展示。
 */
@RestController
@RequestMapping("/api/dlp/soar")
public class SoarPlaybookController {

    private final SoarPlaybookService service;

    public SoarPlaybookController(SoarPlaybookService service) {
        this.service = service;
    }

    @GetMapping("/playbooks")
    public ApiResult<Map<String, Object>> playbooks(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean enabled) {
        return ApiResult.ok(service.playbooks(keyword, enabled));
    }
}

package com.dlp.platform.xdr.api;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.xdr.service.XdrService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * XDR REST 接口。
 * - POST /api/xdr/alerts/query   告警查询（Req 5.1/5.2）
 * - POST /api/xdr/alerts/correlate  关联成事件草稿（Req 5.3/5.4）
 */
@RestController
@RequestMapping("/api/xdr")
public class XdrController {

    private final XdrService service;

    public XdrController(XdrService service) {
        this.service = service;
    }

    @PostMapping("/alerts/query")
    public Page<Alert> listAlerts(@Valid @RequestBody AlertQueryRequest request) {
        return service.listAlerts(request);
    }

    @PostMapping("/alerts/correlate")
    public IncidentDraft correlate(@Valid @RequestBody CorrelateRequest request) {
        return service.correlate(request);
    }
}

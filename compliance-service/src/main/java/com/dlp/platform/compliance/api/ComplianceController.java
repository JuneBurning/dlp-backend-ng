package com.dlp.platform.compliance.api;

import com.dlp.platform.compliance.service.ComplianceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 合规 REST 接口。
 * - GET  /api/compliance/dashboard   合规仪表盘（Req 11.1/11.2）
 * - POST /api/compliance/reports      生成并导出报表（Req 11.3–11.5）
 */
@RestController
@RequestMapping("/api/compliance")
public class ComplianceController {

    private final ComplianceService service;

    public ComplianceController(ComplianceService service) {
        this.service = service;
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard() {
        return service.getDashboard();
    }

    @PostMapping("/reports")
    public ReportResponse reports() {
        return service.generateReport();
    }
}

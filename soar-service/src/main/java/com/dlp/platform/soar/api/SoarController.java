package com.dlp.platform.soar.api;

import com.dlp.platform.soar.domain.Integration;
import com.dlp.platform.soar.service.SoarService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SOAR REST 接口。
 * - POST /api/soar/playbooks/trigger        触发 playbook（Req 8.1/8.2）
 * - POST /api/soar/actions/execute           执行动作（Req 8.3/8.4）
 * - GET  /api/soar/jobs/{jobId}               查询任务状态（Req 8.5/8.6）
 * - POST /api/soar/integrations              注册集成（Req 8.7）
 */
@RestController
@RequestMapping("/api/soar")
public class SoarController {

    private final SoarService service;

    public SoarController(SoarService service) {
        this.service = service;
    }

    @PostMapping("/playbooks/trigger")
    public TriggerResult trigger(@Valid @RequestBody TriggerPlaybookRequest request) {
        return service.triggerPlaybook(request);
    }

    @PostMapping("/actions/execute")
    public ActionResult execute(@Valid @RequestBody ExecuteActionRequest request) {
        return service.executeAction(request);
    }

    @GetMapping("/jobs/{jobId}")
    public JobStatusResponse jobStatus(@PathVariable String jobId) {
        return service.getJobStatus(jobId);
    }

    @PostMapping("/integrations")
    public Integration registerIntegration(@Valid @RequestBody RegisterIntegrationRequest request) {
        return service.registerIntegration(request);
    }
}

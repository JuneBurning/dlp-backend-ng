package com.dlp.platform.investigation.api;

import com.dlp.platform.investigation.service.InvestigationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 调查/狩猎 REST 接口。
 * - POST   /api/investigation/search                 统一搜索（Req 9.1–9.3）
 * - POST   /api/investigation/hunt                    IOC 狩猎（Req 9.4/9.5）
 * - POST   /api/investigation/ioc/expand              IOC 多跳图扩散（design §3.9）
 * - POST   /api/investigation/evidence/collect        证据收集（Req 9.6/9.7）
 * - POST   /api/investigation/evidence                证据存入（Req 15.1/15.5）
 * - GET    /api/investigation/evidence/{id}/integrity  证据完整性校验（Req 15.2/15.3）
 * - DELETE /api/investigation/evidence/{id}           证据删除（WORM，Req 15.4）
 */
@RestController
@RequestMapping("/api/investigation")
public class InvestigationController {

    private final InvestigationService service;

    public InvestigationController(InvestigationService service) {
        this.service = service;
    }

    @PostMapping("/search")
    public SearchResult search(@Valid @RequestBody SearchRequest request) {
        return service.unifiedSearch(request);
    }

    @PostMapping("/hunt")
    public HuntResult hunt(@Valid @RequestBody HuntRequest request) {
        return service.huntByIOC(request);
    }

    @PostMapping("/ioc/expand")
    public IocExpansion expandIoc(@Valid @RequestBody IocExpandRequest request) {
        return service.expandIoc(request);
    }

    @PostMapping("/evidence/collect")
    public EvidenceBundle collect(@Valid @RequestBody CollectEvidenceRequest request) {
        return service.collectEvidence(request);
    }

    @PostMapping("/evidence")
    public StoreEvidenceResponse store(@Valid @RequestBody StoreEvidenceRequest request) {
        return service.storeEvidence(request);
    }

    @GetMapping("/evidence/{evidenceId}/integrity")
    public IntegrityResponse integrity(@PathVariable String evidenceId) {
        return service.verifyIntegrity(evidenceId);
    }

    @DeleteMapping("/evidence/{evidenceId}")
    public void delete(@PathVariable String evidenceId) {
        service.deleteEvidence(evidenceId);
    }
}

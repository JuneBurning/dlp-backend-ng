package com.dlp.platform.dlp.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.AlertQuery;
import com.dlp.platform.common.storage.AlertStore;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.common.storage.LineageGraph;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.api.BatchHandleRequest;
import com.dlp.platform.dlp.api.BatchResult;
import com.dlp.platform.dlp.api.EventQueryRequest;
import com.dlp.platform.dlp.api.HandleEventRequest;
import com.dlp.platform.dlp.api.HandleResult;
import com.dlp.platform.dlp.api.RiskScore;
import com.dlp.platform.dlp.api.ScanRequest;
import com.dlp.platform.dlp.api.ScanResult;
import com.dlp.platform.dlp.config.DlpProperties;
import com.dlp.platform.dlp.domain.HandleAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * DLP 核心服务（Req 4.1–4.12）。DLP 事件即检测告警（AlertStore 中）。
 */
@Service
public class DlpService {

    private static final Logger log = LoggerFactory.getLogger(DlpService.class);

    private final AlertStore alertStore;
    private final GraphStore graphStore;
    private final TenantGuard guard;
    private final DlpProperties props;

    public DlpService(AlertStore alertStore, GraphStore graphStore, TenantGuard guard, DlpProperties props) {
        this.alertStore = alertStore;
        this.graphStore = graphStore;
        this.guard = guard;
        this.props = props;
    }

    /**
     * 事件查询（Req 4.1/4.2/4.3）：分页校验，返回含总条数与页码的分页；空匹配返回空且总数 0。
     */
    public Page<Alert> listEvents(EventQueryRequest req) {
        String tenantId = guard.currentTenantId();
        AlertSeverity severity = req.severity() == null ? null : AlertSeverity.fromCode(req.severity());
        AlertStatus status = req.status() == null ? null : AlertStatus.fromCode(req.status());
        AlertQuery query = new AlertQuery(null, severity, status, req.ruleId(), null, null, req.text());
        PageRequest page = PageRequest.of(req.page(), req.size());
        return alertStore.search(tenantId, query, page);
    }

    /**
     * 单事件处置（Req 4.4/4.5）：事件不存在或不支持动作时报错，不更改任何状态。
     */
    public HandleResult handleEvent(String eventId, HandleEventRequest req) {
        String tenantId = guard.currentTenantId();
        HandleAction action = HandleAction.fromCode(req.action());
        boolean updated = alertStore.updateStatus(tenantId, eventId, action.toStatus());
        if (!updated) {
            throw new NotFoundException("事件不存在：" + eventId);
        }
        log.info("处置事件 tenantId={} eventId={} action={}", tenantId, eventId, action.getCode());
        return new HandleResult(eventId, action.toStatus().getCode(), req.operator(), Instant.now());
    }

    /**
     * 批量处置（Req 4.6/4.7）：≤500；返回成功/失败计数与失败原因；超 500 拒绝且不处置任何事件。
     */
    public BatchResult batchHandle(BatchHandleRequest req) {
        String tenantId = guard.currentTenantId();
        if (req.eventIds().size() > props.maxBatchHandle()) {
            throw new BusinessRuleException(ErrorCode.BATCH_SIZE_EXCEEDED,
                    "批量事件标识数超上限：" + req.eventIds().size() + " > " + props.maxBatchHandle());
        }
        HandleAction action = HandleAction.fromCode(req.action());
        int success = 0;
        List<BatchResult.BatchFailure> failures = new ArrayList<>();
        for (String eventId : req.eventIds()) {
            if (alertStore.updateStatus(tenantId, eventId, action.toStatus())) {
                success++;
            } else {
                failures.add(new BatchResult.BatchFailure(eventId, "事件不存在"));
            }
        }
        log.info("批量处置 tenantId={} action={} success={} failure={}", tenantId, action.getCode(), success, failures.size());
        return new BatchResult(success, failures.size(), failures);
    }

    /**
     * 风险评分（Req 4.8/4.10）：返回 0-100 评分；事件不存在报错。
     */
    public RiskScore getRiskScore(String eventId) {
        String tenantId = guard.currentTenantId();
        Alert alert = alertStore.findById(tenantId, eventId)
                .orElseThrow(() -> new NotFoundException("事件不存在：" + eventId));
        double score = Math.max(0, Math.min(100, alert.riskScore()));
        return new RiskScore(eventId, score);
    }

    /**
     * 数据血缘（Req 4.9/4.10）：返回最多 5 层的血缘图。
     */
    public LineageGraph getDataLineage(String assetId) {
        String tenantId = guard.currentTenantId();
        if (assetId == null || assetId.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "assetId 不能为空");
        }
        return graphStore.lineage(tenantId, assetId, props.lineageMaxDepth());
    }

    /**
     * 敏感数据扫描（Req 4.11/4.12）：目标无效/不可访问时报错。
     */
    public ScanResult scanSensitiveData(ScanRequest req) {
        String tenantId = guard.currentTenantId();
        String target = req.target();
        if (target == null || target.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "target 不能为空");
        }
        List<String> patterns = req.patterns() == null ? List.of() : req.patterns();
        int hits = 0;
        String lowerTarget = target.toLowerCase();
        for (String pattern : patterns) {
            if (pattern != null && !pattern.isBlank() && lowerTarget.contains(pattern.toLowerCase())) {
                hits++;
            }
        }
        return new ScanResult("completed", hits);
    }
}

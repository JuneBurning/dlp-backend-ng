package com.dlp.platform.xdr.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.enums.XdrDomain;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.AlertQuery;
import com.dlp.platform.common.storage.AlertStore;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.xdr.api.AlertQueryRequest;
import com.dlp.platform.xdr.api.CorrelateRequest;
import com.dlp.platform.xdr.api.IncidentDraft;
import com.dlp.platform.xdr.config.XdrProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * XDR 服务（Req 5.1–5.4）：告警查询与关联成事件草稿。
 */
@Service
public class XdrService {

    private static final Logger log = LoggerFactory.getLogger(XdrService.class);

    private final AlertStore alertStore;
    private final TenantGuard guard;
    private final XdrProperties props;

    public XdrService(AlertStore alertStore, TenantGuard guard, XdrProperties props) {
        this.alertStore = alertStore;
        this.guard = guard;
        this.props = props;
    }

    /** 告警查询（Req 5.1/5.2）：域校验 + 分页校验。 */
    public Page<Alert> listAlerts(AlertQueryRequest req) {
        String tenantId = guard.currentTenantId();
        XdrDomain domain = XdrDomain.fromCode(req.domain()); // 非法域抛 IllegalArgumentException
        AlertSeverity severity = req.severity() == null ? null : AlertSeverity.fromCode(req.severity());
        AlertStatus status = req.status() == null ? null : AlertStatus.fromCode(req.status());
        PageRequest page = PageRequest.of(req.page(), req.size());
        AlertQuery query = new AlertQuery(domain.getCode(), severity, status, req.ruleId(), null, null, req.text());
        return alertStore.search(tenantId, query, page);
    }

    /** 关联告警成事件草稿（Req 5.3/5.4）：2-500 个且均存在。 */
    public IncidentDraft correlate(CorrelateRequest req) {
        String tenantId = guard.currentTenantId();
        List<String> ids = req.alertIds();
        int size = ids.size();
        if (size < props.correlateMin() || size > props.correlateMax()) {
            throw new BusinessRuleException(ErrorCode.BATCH_SIZE_EXCEEDED,
                    "关联告警数需在 " + props.correlateMin() + "-" + props.correlateMax() + " 之间，实际：" + size);
        }
        var existing = alertStore.findByIds(tenantId, ids);
        if (existing.size() != ids.size()) {
            Set<String> existingIds = existing.stream().map(Alert::alertId).collect(Collectors.toSet());
            List<String> missing = ids.stream().filter(id -> !existingIds.contains(id)).toList();
            throw new BusinessRuleException(ErrorCode.NOT_FOUND,
                    "无法关联：以下告警不存在：" + missing);
        }
        String incidentId = UUID.randomUUID().toString();
        log.info("关联告警成事件草稿 tenantId={} incidentId={} alerts={}", tenantId, incidentId, size);
        return new IncidentDraft(incidentId, List.copyOf(ids), "draft", null);
    }
}

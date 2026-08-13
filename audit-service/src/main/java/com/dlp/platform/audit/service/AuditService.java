package com.dlp.platform.audit.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventQuery;
import com.dlp.platform.common.storage.EventSearchStore;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.audit.api.AuditQueryRequest;
import com.dlp.platform.audit.api.ExportAck;
import com.dlp.platform.audit.api.ExportRequest;
import com.dlp.platform.audit.api.ScreenRecordingRef;
import com.dlp.platform.audit.config.AuditProperties;
import com.dlp.platform.audit.repository.ExportJobStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * 审计服务（六大通道查询/录屏引用/导出，Req 3.1–3.6）。
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final EventSearchStore eventSearchStore;
    private final ObjectStore objectStore;
    private final TenantGuard guard;
    private final AuditProperties props;
    private final ExportJobStore exportJobStore;

    public AuditService(EventSearchStore eventSearchStore, ObjectStore objectStore, TenantGuard guard,
                         AuditProperties props, ExportJobStore exportJobStore) {
        this.eventSearchStore = eventSearchStore;
        this.objectStore = objectStore;
        this.guard = guard;
        this.props = props;
        this.exportJobStore = exportJobStore;
    }

    /**
     * 审计查询（Req 3.1/3.2）：通道/时间范围/分页校验，返回含总记录数与总页数的分页结果。
     */
    public Page<TelemetryEvent> query(AuditQueryRequest req) {
        String tenantId = guard.currentTenantId();
        Channel channel = requireAuditChannel(req.channel());
        validateTimeRange(req.from(), req.to());
        PageRequest page = PageRequest.of(req.page(), req.size());
        EventQuery query = new EventQuery(channel, req.from(), req.to(), req.text());
        Page<TelemetryEvent> result = eventSearchStore.search(tenantId, query, page);
        log.debug("审计查询 tenantId={} channel={} total={}", tenantId, channel.getCode(), result.getTotalCount());
        return result;
    }

    /**
     * 屏幕审计事件录屏引用（Req 3.3/3.4）：事件不存在或录屏对象不可用时返回错误。
     */
    public ScreenRecordingRef getScreenRecording(String eventId) {
        String tenantId = guard.currentTenantId();
        TelemetryEvent event = eventSearchStore.findById(tenantId, eventId)
                .orElseThrow(() -> new NotFoundException("审计事件不存在：" + eventId));
        if (event.channel() != Channel.SCREEN) {
            throw new ValidationException(ErrorCode.VALIDATION_FAILED, "事件非屏幕通道，无录屏：" + eventId);
        }
        Object ref = event.payload().get("recordingRef");
        if (ref == null) {
            throw new NotFoundException("录屏不可用：事件 " + eventId + " 无 recordingRef");
        }
        String objectRef = String.valueOf(ref);
        if (!objectStore.exists(objectRef)) {
            throw new NotFoundException("录屏对象在对象存储中不可用：" + objectRef);
        }
        return new ScreenRecordingRef(objectRef, eventId);
    }

    /**
     * 异步导出（Req 3.5/3.6）：匹配记录超过上限时拒绝。
     */
    public ExportAck export(ExportRequest req) {
        String tenantId = guard.currentTenantId();
        Channel channel = requireAuditChannel(req.channel());
        validateTimeRange(req.from(), req.to());

        long matched = eventSearchStore.search(tenantId,
                new EventQuery(channel, req.from(), req.to(), req.text()),
                PageRequest.of(1, 1)).getTotalCount();
        if (matched > props.maxExportRecords()) {
            throw new BusinessRuleException(ErrorCode.BATCH_OVERSIZE,
                    "导出结果集超出上限：" + matched + " > " + props.maxExportRecords());
        }
        String jobId = exportJobStore.create(tenantId, channel.getCode());
        log.info("创建导出任务 tenantId={} channel={} jobId={} matched={}", tenantId, channel.getCode(), jobId, matched);
        return new ExportAck(jobId, matched, "pending", Instant.now());
    }

    private Channel requireAuditChannel(String code) {
        Channel channel = Channel.fromCode(code);
        if (!channel.isAuditChannel()) {
            throw new ValidationException(ErrorCode.INVALID_PARAMETER,
                    "通道不属于六大审计通道：" + code);
        }
        return channel;
    }

    private void validateTimeRange(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ValidationException(ErrorCode.INVALID_TIME_RANGE, "起始时间晚于结束时间");
        }
    }
}

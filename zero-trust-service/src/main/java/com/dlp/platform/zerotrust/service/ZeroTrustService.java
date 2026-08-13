package com.dlp.platform.zerotrust.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.enums.TrustDecision;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.zerotrust.api.EnforceRequest;
import com.dlp.platform.zerotrust.api.EnforcementAck;
import com.dlp.platform.zerotrust.api.EvaluateRequest;
import com.dlp.platform.zerotrust.api.TrustDecisionResponse;
import com.dlp.platform.zerotrust.domain.Segment;
import com.dlp.platform.zerotrust.domain.Session;
import com.dlp.platform.zerotrust.domain.TrustEvent;
import com.dlp.platform.zerotrust.repository.SegmentStore;
import com.dlp.platform.zerotrust.repository.SessionStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 零信任服务（Req 7.1–7.5）。评估/执行产出 {@link TrustEvent} 经 {@link EventBus} 发布到
 * {@link Topics#TRUST_EVENTS}（dlp.bus.provider=kafka 时走真实 Kafka）。
 */
@Service
public class ZeroTrustService {

    private static final Logger log = LoggerFactory.getLogger(ZeroTrustService.class);

    private final SessionStore sessionStore;
    private final SegmentStore segmentStore;
    private final EventBus eventBus;
    private final TenantGuard guard;

    public ZeroTrustService(SessionStore sessionStore, SegmentStore segmentStore,
                            EventBus eventBus, TenantGuard guard) {
        this.sessionStore = sessionStore;
        this.segmentStore = segmentStore;
        this.eventBus = eventBus;
        this.guard = guard;
    }

    /**
     * 持续信任评估（Req 7.1/7.2）：500ms 内返回 allow/deny/mfa；缺必需上下文字段拒绝。
     * 简化策略：受信主体→放行；阻断来源→拒绝；其余→二次验证。
     */
    public TrustDecisionResponse evaluateTrust(EvaluateRequest req) {
        // subject/resource/source 的非空由 @Valid 保证；服务层二次校验以防直调
        requireNonBlank("subject", req.subject());
        requireNonBlank("resource", req.resource());
        requireNonBlank("source", req.source());

        TrustDecision decision = decide(req.subject(), req.resource(), req.source(), req.context());
        log.info("信任评估 subject={} resource={} decision={}", req.subject(), req.resource(), decision);
        publish(new TrustEvent(guard.currentTenantId(), req.subject(), req.resource(), null,
                decision, true, "evaluated", null));
        return new TrustDecisionResponse(req.subject(), req.resource(), decision, null);
    }

    /**
     * 策略执行（Req 7.3/7.4）：会话不存在/失效时不执行并返回失败确认。
     */
    public EnforcementAck enforcePolicy(EnforceRequest req) {
        String tenantId = guard.currentTenantId();
        EnforcementAck ack = sessionStore.findById(tenantId, req.sessionId())
                .map(session -> {
                    if (!session.isValid()) {
                        return new EnforcementAck(req.sessionId(), false, "会话已失效");
                    }
                    log.info("执行策略 sessionId={} decision={}", req.sessionId(), req.decision());
                    return new EnforcementAck(req.sessionId(), true, "executed");
                })
                .orElseGet(() -> new EnforcementAck(req.sessionId(), false, "会话不存在"));
        publish(new TrustEvent(tenantId, null, null, req.sessionId(),
                req.decision(), ack.success(), ack.reason(), null));
        return ack;
    }

    /** 微隔离网段列表（Req 7.5）：无网段时返回空列表。 */
    public List<Segment> listSegments() {
        return segmentStore.findByTenant(guard.currentTenantId());
    }

    private void publish(TrustEvent event) {
        try {
            eventBus.publish(Topics.TRUST_EVENTS, event.tenantId(), event.tenantId(), event);
        } catch (Exception e) {
            log.warn("信任事件发布失败: {}", e.getMessage());
        }
    }

    private TrustDecision decide(String subject, String resource, String source, Map<String, Object> context) {
        if (subject != null && subject.startsWith("trusted-")) {
            return TrustDecision.ALLOW;
        }
        if ("blocked".equalsIgnoreCase(source)) {
            return TrustDecision.DENY;
        }
        if (context != null && Boolean.TRUE.equals(context.get("requireMfa"))) {
            return TrustDecision.MFA;
        }
        return TrustDecision.MFA;
    }

    private void requireNonBlank(String field, String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "缺失必需上下文字段：" + field);
        }
    }
}

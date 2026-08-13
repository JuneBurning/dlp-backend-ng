package com.dlp.platform.zerotrust.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.TrustDecision;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.zerotrust.api.EnforceRequest;
import com.dlp.platform.zerotrust.api.EnforcementAck;
import com.dlp.platform.zerotrust.api.EvaluateRequest;
import com.dlp.platform.zerotrust.api.TrustDecisionResponse;
import com.dlp.platform.zerotrust.domain.Segment;
import com.dlp.platform.zerotrust.domain.Session;
import com.dlp.platform.zerotrust.repository.InMemorySegmentStore;
import com.dlp.platform.zerotrust.repository.InMemorySessionStore;
import com.dlp.platform.zerotrust.repository.SegmentStore;
import com.dlp.platform.zerotrust.repository.SessionStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 零信任服务单元测试（Req 7.1–7.5 的边界与错误分支）。
 */
class ZeroTrustServiceTest {

    private static final String TENANT = "t1";

    private SessionStore sessionStore;
    private SegmentStore segmentStore;
    private ZeroTrustService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        sessionStore = new InMemorySessionStore();
        segmentStore = new InMemorySegmentStore();
        service = new ZeroTrustService(sessionStore, segmentStore, new InMemoryEventBus(),
                new TenantGuard(new InMemorySecurityAuditAlerter()));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @Test
    void evaluate_missingContextField_rejected() {
        assertThatThrownBy(() -> service.evaluateTrust(new EvaluateRequest("subj", "res", "  ", Map.of())))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void evaluate_decisions() {
        assertThat(service.evaluateTrust(new EvaluateRequest("trusted-user", "res", "10.0.0.1", Map.of())).decision())
                .isEqualTo(TrustDecision.ALLOW);
        assertThat(service.evaluateTrust(new EvaluateRequest("user", "res", "blocked", Map.of())).decision())
                .isEqualTo(TrustDecision.DENY);
        assertThat(service.evaluateTrust(new EvaluateRequest("user", "res", "10.0.0.1", Map.of())).decision())
                .isEqualTo(TrustDecision.MFA);
    }

    @Test
    void enforce_sessionNotFound_returnsFailedAck() {
        EnforcementAck ack = service.enforcePolicy(new EnforceRequest("missing", TrustDecision.ALLOW));
        assertThat(ack.success()).isFalse();
        assertThat(ack.reason()).contains("会话不存在");
    }

    @Test
    void enforce_sessionExpired_returnsFailedAck() {
        Session expired = new Session("s1", TENANT, "u1", Instant.now().minusSeconds(60), true);
        sessionStore.put(expired);
        EnforcementAck ack = service.enforcePolicy(new EnforceRequest("s1", TrustDecision.ALLOW));
        assertThat(ack.success()).isFalse();
        assertThat(ack.reason()).contains("会话已失效");
    }

    @Test
    void enforce_happy_returnsSuccessAck() {
        Session valid = new Session("s1", TENANT, "u1", Instant.now().plusSeconds(3600), true);
        sessionStore.put(valid);
        EnforcementAck ack = service.enforcePolicy(new EnforceRequest("s1", TrustDecision.DENY));
        assertThat(ack.success()).isTrue();
    }

    @Test
    void listSegments_empty_returnsEmptyList() {
        List<Segment> segments = service.listSegments();
        assertThat(segments).isEmpty();
    }

    @Test
    void listSegments_happy_returnsSegments() {
        segmentStore.put(new Segment("seg1", TENANT, "prod", "10.0.0.0/24"));
        assertThat(service.listSegments()).hasSize(1);
    }
}

package com.dlp.platform.ingest.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.exception.AuthException;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.RateLimitException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.ingest.api.IngestBatchRequest;
import com.dlp.platform.ingest.config.IngestProperties;
import com.dlp.platform.ingest.domain.AgentConfig;
import com.dlp.platform.ingest.domain.AgentInfo;
import com.dlp.platform.ingest.domain.AgentToken;
import com.dlp.platform.ingest.domain.IngestAck;
import com.dlp.platform.ingest.ratelimit.RateLimitResult;
import com.dlp.platform.ingest.ratelimit.RateLimiter;
import com.dlp.platform.ingest.registry.InMemoryAgentRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 摄取服务单元测试（Req 1.1–1.8 的边界与错误分支）。
 */
class IngestServiceTest {

    private static final String TENANT = "t1";
    private static final String OTHER_TENANT = "t2";

    private InMemoryEventBus eventBus;
    private InMemoryAgentRegistry registry;
    private TenantGuard tenantGuard;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        eventBus = new InMemoryEventBus();
        objectMapper = new ObjectMapper();
        tenantGuard = new TenantGuard(new InMemorySecurityAuditAlerter());
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private IngestProperties props(int maxCount, int maxBytes, int capacity, int refill) {
        return new IngestProperties(maxCount, maxBytes, capacity, refill, 86400);
    }

    private IngestService service(IngestProperties props) {
        // 默认用 permit-always mock 限流器（本测试聚焦采集流，限流逻辑由 RedisTokenBucketRateLimiterTest 覆盖）
        RateLimiter limiter = mock(RateLimiter.class);
        when(limiter.tryAcquire(any())).thenReturn(RateLimitResult.permitted());
        return service(props, limiter);
    }

    private IngestService service(IngestProperties props, RateLimiter limiter) {
        registry = new InMemoryAgentRegistry(props);
        return new IngestService(registry, limiter, eventBus, objectMapper, tenantGuard, props);
    }

    private AgentToken registerAgent(IngestService svc, String agentId) {
        return svc.registerAgent(new AgentInfo(agentId, "host-1", "linux", "1.0.0"));
    }

    @Test
    void registerAgent_missingFields_isRejected() {
        IngestService svc = service(props(10000, 10_485_760, 100, 20));
        assertThatThrownBy(() -> svc.registerAgent(new AgentInfo("a1", "", "linux", "1.0.0")))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
    }

    @Test
    void registerAgent_success_returnsNonExpiredTokenWithin24h() {
        IngestService svc = service(props(10000, 10_485_760, 100, 20));
        AgentToken token = registerAgent(svc, "a1");
        assertThat(token.token()).isNotBlank();
        assertThat(token.tenantId()).isEqualTo(TENANT);
        assertThat(token.expiresAt()).isAfter(Instant.now());
        assertThat(token.expiresAt()).isBefore(Instant.now().plusSeconds(86400 + 1));
    }

    @Test
    void heartbeat_returnsConfigWithVersion() {
        IngestService svc = service(props(10000, 10_485_760, 100, 20));
        AgentToken token = registerAgent(svc, "a1");
        AgentConfig config = svc.heartbeat(token.token());
        assertThat(config.configVersion()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void heartbeat_invalidToken_isRejected() {
        IngestService svc = service(props(10000, 10_485_760, 100, 20));
        assertThatThrownBy(() -> svc.heartbeat("invalid-token"))
                .isInstanceOf(AuthException.class);
    }

    @Test
    void ingestBatch_authFailure_isRejected() {
        IngestService svc = service(props(10000, 10_485_760, 100, 20));
        IngestBatchRequest req = new IngestBatchRequest("email", List.of(Map.of("eventId", "e1")));
        assertThatThrownBy(() -> svc.ingestBatch("bad-token", req))
                .isInstanceOf(AuthException.class);
    }

    @Test
    void ingestBatch_crossTenantToken_isRejected() {
        // 在 OTHER_TENANT 下注册的 agent，令牌租户与上下文 TENANT 不匹配
        IngestService svc = service(props(10000, 10_485_760, 100, 20));
        // 切到 OTHER_TENANT 注册
        TenantContextHolder.set(new TenantContext(OTHER_TENANT, UUID.randomUUID().toString()));
        AgentToken token = registerAgent(svc, "a-other");
        // 切回 TENANT 上下文，此时令牌租户 = OTHER_TENANT
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        IngestBatchRequest req = new IngestBatchRequest("email", List.of(Map.of("eventId", "e1")));
        assertThatThrownBy(() -> svc.ingestBatch(token.token(), req))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void ingestBatch_oversizeCount_isRejected() {
        IngestService svc = service(props(2, 10_485_760, 100, 20)); // maxCount=2
        AgentToken token = registerAgent(svc, "a1");
        IngestBatchRequest req = new IngestBatchRequest("email",
                List.of(Map.of("eventId", "e1"), Map.of("eventId", "e2"), Map.of("eventId", "e3")));
        assertThatThrownBy(() -> svc.ingestBatch(token.token(), req))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.BATCH_OVERSIZE);
    }

    @Test
    void ingestBatch_oversizeBytes_isRejected() {
        IngestService svc = service(props(10000, 100, 100, 20)); // maxBytes=100
        AgentToken token = registerAgent(svc, "a1");
        // 构造一个明显超过 100 字节的批次
        IngestBatchRequest req = new IngestBatchRequest("email",
                List.of(Map.of("eventId", "e1", "data", "x".repeat(200))));
        assertThatThrownBy(() -> svc.ingestBatch(token.token(), req))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.BATCH_OVERSIZE);
    }

    @Test
    void ingestBatch_unknownChannel_isRejected() {
        IngestService svc = service(props(10000, 10_485_760, 100, 20));
        AgentToken token = registerAgent(svc, "a1");
        IngestBatchRequest req = new IngestBatchRequest("unknown-channel", List.of(Map.of("eventId", "e1")));
        assertThatThrownBy(() -> svc.ingestBatch(token.token(), req))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ingestBatch_rateLimited_returnsRetryAfter() {
        IngestProperties props = props(10000, 10_485_760, 1, 1); // capacity=1
        // mock 限流器：首次放行、第二次拒绝（IngestService 须把拒绝转为 RateLimitException）
        RateLimiter limiter = mock(RateLimiter.class);
        when(limiter.tryAcquire(any())).thenReturn(RateLimitResult.permitted(), RateLimitResult.denied(1));
        IngestService svc = service(props, limiter);
        AgentToken token = registerAgent(svc, "a1");
        IngestBatchRequest req = new IngestBatchRequest("email", List.of(Map.of("eventId", "e1")));
        // 第一次：放行
        IngestAck ack = svc.ingestBatch(token.token(), req);
        assertThat(ack.receivedCount()).isEqualTo(1);
        // 第二次：限流器拒绝 → RateLimitException
        assertThatThrownBy(() -> svc.ingestBatch(token.token(), req))
                .isInstanceOf(RateLimitException.class)
                .extracting("retryAfterSeconds")
                .matches(v -> ((long) v) >= 1);
    }

    @Test
    void ingestBatch_success_normalizesAndPublishesToChannelTopic() {
        IngestService svc = service(props(10000, 10_485_760, 100, 20));
        AgentToken token = registerAgent(svc, "a1");
        IngestBatchRequest req = new IngestBatchRequest("file", List.of(
                Map.of("eventId", "e1", "timestamp", Instant.now().toString(),
                        "host", "h1", "user", "u1", "ip", "10.0.0.1",
                        "filePath", "/secret.doc", "labels", Map.of("env", "prod")),
                Map.of("eventId", "e2", "filePath", "/public.txt")
        ));
        IngestAck ack = svc.ingestBatch(token.token(), req);
        assertThat(ack.receivedCount()).isEqualTo(2);
        assertThat(ack.channel()).isEqualTo("file");

        List<EventBusMessage> messages = eventBus.history("raw-events-file");
        assertThat(messages).hasSize(2);
        // 校验归一化结果
        TelemetryEvent first = (TelemetryEvent) messages.get(0).payload();
        assertThat(first.tenantId()).isEqualTo(TENANT);
        assertThat(first.channel()).isEqualTo(Channel.FILE);
        assertThat(first.eventId()).isEqualTo("e1");
        assertThat(first.source().agentId()).isEqualTo("a1");
        assertThat(first.source().host()).isEqualTo("h1");
        assertThat(first.labels()).containsEntry("env", "prod");
        // payload 仅保留通道特定字段（公共字段已被剥离）
        assertThat(first.payload()).containsKey("filePath");
        assertThat(first.payload()).doesNotContainKey("eventId").doesNotContainKey("channel");
    }
}

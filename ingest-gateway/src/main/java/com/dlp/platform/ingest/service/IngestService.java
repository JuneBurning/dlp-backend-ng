package com.dlp.platform.ingest.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.RateLimitException;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ingest.api.IngestBatchRequest;
import com.dlp.platform.ingest.config.IngestProperties;
import com.dlp.platform.ingest.domain.AgentConfig;
import com.dlp.platform.ingest.domain.AgentInfo;
import com.dlp.platform.ingest.domain.AgentToken;
import com.dlp.platform.ingest.domain.IngestAck;
import com.dlp.platform.ingest.ratelimit.RateLimitResult;
import com.dlp.platform.ingest.ratelimit.RateLimiter;
import com.dlp.platform.ingest.registry.AgentRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 摄取服务。编排鉴权、限流、批次校验、ECS 归一化与事件总线发布（Req 1.1–1.8）。
 */
@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);

    /** raw-events 分通道 Topic 前缀。 */
    public static final String RAW_EVENTS_TOPIC_PREFIX = "raw-events-";

    private final AgentRegistry agentRegistry;
    private final RateLimiter rateLimiter;
    private final EventBus eventBus;
    private final ObjectMapper objectMapper;
    private final TenantGuard tenantGuard;
    private final IngestProperties props;

    public IngestService(AgentRegistry agentRegistry, RateLimiter rateLimiter, EventBus eventBus,
                         ObjectMapper objectMapper, TenantGuard tenantGuard, IngestProperties props) {
        this.agentRegistry = agentRegistry;
        this.rateLimiter = rateLimiter;
        this.eventBus = eventBus;
        this.objectMapper = objectMapper;
        this.tenantGuard = tenantGuard;
        this.props = props;
    }

    /** Agent 注册（Req 1.5/1.6）。 */
    public AgentToken registerAgent(AgentInfo info) {
        String tenantId = tenantGuard.currentTenantId();
        return agentRegistry.register(tenantId, info);
    }

    /** Agent 心跳（Req 1.7）：令牌鉴权 → 校验租户匹配 → 返回配置。 */
    public AgentConfig heartbeat(String token) {
        AgentToken t = agentRegistry.authenticate(token);
        tenantGuard.requireTenantMatch(t.tenantId());
        return agentRegistry.heartbeat(t.agentId());
    }

    /** 摄取批次（Req 1.1–1.4）。 */
    public IngestAck ingestBatch(String token, IngestBatchRequest request) {
        // 1. 鉴权（Req 1.4）
        AgentToken t = agentRegistry.authenticate(token);
        tenantGuard.requireTenantMatch(t.tenantId());
        String tenantId = t.tenantId();

        // 2. 限流（Req 1.8）
        RateLimitResult rate = rateLimiter.tryAcquire(tenantId);
        if (!rate.allowed()) {
            throw new RateLimitException(rate.retryAfterSeconds());
        }

        // 3. 通道解析
        Channel channel = Channel.fromCode(request.channel());

        // 4. 批次校验：事件数与字节数（Req 1.2）
        int count = request.events().size();
        if (count > props.maxBatchCount()) {
            throw new BusinessRuleException(ErrorCode.BATCH_OVERSIZE,
                    "批次事件数超限：" + count + " > " + props.maxBatchCount());
        }
        int bytes = serializedSize(request);
        if (bytes > props.maxBatchBytes()) {
            throw new BusinessRuleException(ErrorCode.BATCH_OVERSIZE,
                    "批次体积超限：" + bytes + " > " + props.maxBatchBytes() + " 字节");
        }

        // 5. ECS 归一化与发布
        String topic = RAW_EVENTS_TOPIC_PREFIX + channel.getCode();
        for (Map<String, Object> raw : request.events()) {
            TelemetryEvent event = normalize(tenantId, channel, t.agentId(), raw);
            eventBus.publish(topic, tenantId, tenantId, event);
        }

        log.info("摄取批次完成 tenantId={} channel={} count={}", tenantId, channel.getCode(), count);
        return new IngestAck(UUID.randomUUID().toString(), count, tenantId, channel.getCode(), Instant.now());
    }

    /**
     * ECS 风格归一化：从原始事件抽取公共字段，非必填补空（Req 1.1）。
     */
    @SuppressWarnings("unchecked")
    private TelemetryEvent normalize(String tenantId, Channel channel, String agentId, Map<String, Object> raw) {
        String eventId = stringOr(raw.get("eventId"), UUID.randomUUID().toString());
        Instant timestamp = instantOr(raw.get("timestamp"), Instant.now());
        String host = stringOr(raw.get("host"), null);
        String user = stringOr(raw.get("user"), null);
        String ip = stringOr(raw.get("ip"), null);
        TelemetryEvent.EventSource source = new TelemetryEvent.EventSource(agentId, host, user, ip);

        Map<String, Object> payload = new HashMap<>(raw);
        // 移除已映射到公共字段的键，payload 仅保留通道特定字段
        payload.remove("eventId");
        payload.remove("tenantId");
        payload.remove("channel");
        payload.remove("timestamp");
        payload.remove("host");
        payload.remove("user");
        payload.remove("ip");
        payload.remove("labels");

        Map<String, String> labels = Map.of();
        Object labelsVal = raw.get("labels");
        if (labelsVal instanceof Map<?, ?> m) {
            Map<String, String> lm = new HashMap<>();
            m.forEach((k, v) -> lm.put(String.valueOf(k), v == null ? "" : String.valueOf(v)));
            labels = lm;
        }

        return new TelemetryEvent(eventId, tenantId, channel, timestamp, source, payload, labels);
    }

    private int serializedSize(IngestBatchRequest request) {
        try {
            return objectMapper.writeValueAsBytes(request).length;
        } catch (Exception e) {
            throw new BusinessRuleException(ErrorCode.VALIDATION_FAILED, "批次序列化失败：" + e.getMessage());
        }
    }

    private static String stringOr(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static Instant instantOr(Object value, Instant fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Instant i) {
            return i;
        }
        if (value instanceof Number n) {
            return Instant.ofEpochMilli(n.longValue());
        }
        try {
            return Instant.parse(String.valueOf(value));
        } catch (Exception e) {
            return fallback;
        }
    }
}

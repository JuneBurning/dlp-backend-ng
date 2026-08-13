package com.dlp.platform.stream;

import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.InMemoryAlertStore;
import com.dlp.platform.common.storage.InMemoryDlqStore;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.stream.config.StreamProperties;
import com.dlp.platform.stream.persistence.DlqRetryProcessor;
import com.dlp.platform.stream.persistence.RawEventConsumer;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;

/**
 * 流处理测试支撑：装配全部内存协作者，供单元/属性测试共享。
 *
 * <p>检测路径已迁移至 flink-jobs（Flink CEP + Aviator 规则引擎 + 广播态热加载）；
 * 本类仅保留 raw 事件持久化 / DLQ 协作者。
 */
public class StreamTestSupport {

    public final InMemoryEventBus eventBus = new InMemoryEventBus();
    public final InMemoryEventStore eventStore = new InMemoryEventStore();
    public final InMemoryAlertStore alertStore = new InMemoryAlertStore();
    public final InMemoryDlqStore dlqStore = new InMemoryDlqStore();
    public final InMemorySecurityAuditAlerter alerter = new InMemorySecurityAuditAlerter();
    public final PolicyRuleMatcher matcher = new PolicyRuleMatcher(new ObjectMapper());

    public RawEventConsumer rawConsumer(StreamProperties props) {
        RawEventConsumer consumer = new RawEventConsumer(eventBus, eventStore, dlqStore, props);
        consumer.subscribeToRawEvents();
        return consumer;
    }

    public DlqRetryProcessor dlqRetryer(StreamProperties props) {
        return new DlqRetryProcessor(dlqStore, eventStore, alerter, props);
    }

    public StreamProperties props(long initial, long max, int maxAttempts) {
        return new StreamProperties(initial, max, maxAttempts, 5000);
    }

    /** 构造一条遥测事件。 */
    public static TelemetryEvent event(String tenantId, Channel channel, String eventId, Map<String, Object> payload) {
        return new TelemetryEvent(eventId, tenantId, channel, Instant.now(),
                new TelemetryEvent.EventSource("agent-1", "host-1", "user-1", "10.0.0.1"),
                payload, Map.of());
    }
}

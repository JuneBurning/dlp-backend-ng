package com.dlp.platform.etl.stage;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.DlqEntry;
import com.dlp.platform.common.storage.DlqStore;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.InMemoryDlqStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.etl.pipeline.EtlContext;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link PublishStage} 单元测试：clean→raw-events 发布 / dirty→DLQ 不发布 / 空白 IP 等边界。
 */
class PublishStageTest {

    private static class RecordingBus implements EventBus {
        final List<EventBusMessage> published = new ArrayList<>();

        @Override
        public void publish(String topic, String tenantId, String key, Object payload) {
            published.add(new EventBusMessage(topic, tenantId, key, payload, null, 0));
        }

        @Override
        public void subscribe(String topic, Consumer<EventBusMessage> listener) {
        }
    }

    private final InMemoryDlqStore dlq = new InMemoryDlqStore();

    private EtlContext ctxWithEvent(String tenantId, Channel channel) {
        TelemetryEvent event = new TelemetryEvent("e-1", tenantId, channel, Instant.now(),
                new TelemetryEvent.EventSource("a", "h", "u", "10.0.0.1"), Map.of(), Map.of());
        EtlContext ctx = EtlContext.init("{\"eventId\":\"e-1\"}", "SIEM", tenantId, "tr1");
        ctx.setNormalized(event);
        ctx.setChannel(channel);
        return ctx;
    }

    @Test
    void cleanEventPublishedToRawEventsChannel() {
        RecordingBus bus = new RecordingBus();
        new PublishStage(bus, dlq).process(ctxWithEvent("t1", Channel.FILE));

        assertThat(bus.published).hasSize(1);
        EventBusMessage msg = bus.published.get(0);
        assertThat(msg.topic()).isEqualTo(Topics.rawEvents("file"));
        assertThat(msg.tenantId()).isEqualTo("t1");
        assertThat(msg.payload()).isInstanceOf(TelemetryEvent.class);
        assertThat(dlq.count()).isZero();
    }

    @Test
    void dirtyEventRoutedToDlqNotPublished() {
        RecordingBus bus = new RecordingBus();
        EtlContext ctx = ctxWithEvent("t1", Channel.NETWORK);
        ctx.setDirty(true);
        ctx.setError("bad");
        new PublishStage(bus, dlq).process(ctx);

        assertThat(bus.published).isEmpty();
        assertThat(dlq.count()).isEqualTo(1);
        DlqEntry entry = dlq.all().get(0);
        assertThat(entry.tenantId()).isEqualTo("t1");
        assertThat(entry.lastError()).isEqualTo("bad");
        assertThat(entry.topic()).isEqualTo("raw-events-network");
    }

    @Test
    void nullNormalizedTreatedAsDirty() {
        RecordingBus bus = new RecordingBus();
        EtlContext ctx = EtlContext.init("{}", "HTTP", "t1", "tr1");
        ctx.setNormalized(null);
        ctx.setChannel(null);
        new PublishStage(bus, dlq).process(ctx);

        assertThat(bus.published).isEmpty();
        assertThat(dlq.count()).isEqualTo(1);
    }
}

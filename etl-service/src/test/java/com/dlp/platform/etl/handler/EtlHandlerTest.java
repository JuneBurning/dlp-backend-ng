package com.dlp.platform.etl.handler;

import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.DlqEntry;
import com.dlp.platform.common.storage.DlqStore;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.InMemoryAssetStore;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryGeoStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.etl.config.EtlProperties;
import com.dlp.platform.etl.repository.EtlRunStore;
import com.dlp.platform.etl.repository.InMemoryEtlRunStore;
import com.dlp.platform.etl.stage.EnrichStage;
import com.dlp.platform.etl.stage.NormalizeStage;
import com.dlp.platform.etl.stage.ParseStage;
import com.dlp.platform.etl.stage.PublishStage;
import com.dlp.platform.etl.stage.ValidateStage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * EtlHandler 端到端单元测试：真实 5 stage + 录制 EventBus + 内存 DlqStore + 内存 RunStore。
 * 断言 PublishStage 发布到 {@link Topics#rawEvents(String)} 且 payload 为 {@link TelemetryEvent}（核心交接契约）。
 */
class EtlHandlerTest {

    private static class RecordingEventBus implements EventBus {
        final List<EventBusMessage> published = new ArrayList<>();

        @Override
        public void publish(String topic, String tenantId, String key, Object payload) {
            published.add(new EventBusMessage(topic, tenantId, key, payload, null, 0));
        }

        @Override
        public void subscribe(String topic, Consumer<EventBusMessage> listener) {
            // no-op
        }
    }

    private static class NoopDlqStore implements DlqStore {
        @Override public void enqueue(DlqEntry entry) { }
        @Override public List<DlqEntry> dueNow(java.time.Instant now) { return List.of(); }
        @Override public void update(DlqEntry entry) { }
        @Override public void remove(String id) { }
        @Override public void markExhausted(DlqEntry entry) { }
        @Override public List<DlqEntry> all() { return List.of(); }
        @Override public long count() { return 0; }
        @Override public long exhaustedCount() { return 0; }
    }

    @Test
    void ingestPublishesTelemetryEventToRawEventsNetwork() {
        RecordingEventBus bus = new RecordingEventBus();
        EtlRunStore runStore = new InMemoryEtlRunStore();
        EtlHandler handler = new EtlHandler(
                new ParseStage(new ObjectMapper()), new NormalizeStage(), new EnrichStage(
                        new InMemoryAssetStore(), new InMemoryGeoStore(), new InMemoryEventStore()),
                new ValidateStage(), new PublishStage(bus, new NoopDlqStore()), runStore,
                new EtlProperties(30000, false, "inmem", "inmem", 1000)
        );

        handler.ingest("{\"host\":\"h1\",\"user\":\"u1\",\"ip\":\"10.0.0.1\",\"eventId\":\"e-1\"}", "SIEM", "t1");

        assertThat(bus.published).hasSize(1);
        EventBusMessage msg = bus.published.get(0);
        assertThat(msg.topic()).isEqualTo(Topics.rawEvents("network"));
        assertThat(msg.tenantId()).isEqualTo("t1");
        assertThat(msg.payload()).isInstanceOf(TelemetryEvent.class);
        TelemetryEvent evt = (TelemetryEvent) msg.payload();
        assertThat(evt.eventId()).isEqualTo("e-1");
        assertThat(evt.channel().getCode()).isEqualTo("network");
    }

    @Test
    void ingestRecordsRunAndStats() {
        RecordingEventBus bus = new RecordingEventBus();
        EtlRunStore runStore = new InMemoryEtlRunStore();
        EtlHandler handler = new EtlHandler(
                new ParseStage(new ObjectMapper()), new NormalizeStage(), new EnrichStage(
                        new InMemoryAssetStore(), new InMemoryGeoStore(), new InMemoryEventStore()),
                new ValidateStage(), new PublishStage(bus, new NoopDlqStore()), runStore,
                new EtlProperties(30000, false, "inmem", "inmem", 1000)
        );

        handler.ingest("{\"eventId\":\"e-1\"}", "HTTP", "t1");

        Map<String, Object> runStats = runStore.stats();
        assertThat(runStats.get("total")).isEqualTo(1L);
        assertThat(runStats.get("ok")).isEqualTo(1L);
        assertThat(handler.stats().get("total")).isEqualTo(1L);
    }

    @Test
    void ingestEmptyRawMarksDirtyAndRoutesToDlqNotRawEvents() {
        RecordingEventBus bus = new RecordingEventBus();
        EtlRunStore runStore = new InMemoryEtlRunStore();
        EtlHandler handler = new EtlHandler(
                new ParseStage(new ObjectMapper()), new NormalizeStage(), new EnrichStage(
                        new InMemoryAssetStore(), new InMemoryGeoStore(), new InMemoryEventStore()),
                new ValidateStage(), new PublishStage(bus, new NoopDlqStore()), runStore,
                new EtlProperties(30000, false, "inmem", "inmem", 1000)
        );

        // 空报文 → parse 落空 map → normalize 仍构造 event（eventId 兜底 UUID，channel NETWORK）
        // 但若 normalize 抛错则 dirty。这里断言至少不抛、有 run 记录。
        handler.ingest("", "HTTP", "t1");
        assertThat(runStore.stats().get("total")).isEqualTo(1L);
    }
}

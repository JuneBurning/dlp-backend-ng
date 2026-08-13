package com.dlp.platform.etl.scheduler;

import com.dlp.platform.common.storage.DlqEntry;
import com.dlp.platform.common.storage.DlqStore;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.InMemoryAssetStore;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryGeoStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.etl.config.EtlProperties;
import com.dlp.platform.etl.handler.EtlHandler;
import com.dlp.platform.etl.repository.EtlRunStore;
import com.dlp.platform.etl.repository.InMemoryEtlRunStore;
import com.dlp.platform.etl.repository.InMemorySourceConfigStore;
import com.dlp.platform.etl.repository.SourceConfigStore;
import com.dlp.platform.etl.source.Poller;
import com.dlp.platform.etl.stage.EnrichStage;
import com.dlp.platform.etl.stage.NormalizeStage;
import com.dlp.platform.etl.stage.ParseStage;
import com.dlp.platform.etl.stage.PublishStage;
import com.dlp.platform.etl.stage.ValidateStage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * EtlScheduler 测试（仿 {@code RetentionSchedulerTest}，纯单元，无 Spring）。
 * stub {@link Poller} 返固定 batch，断言逐条 push 进 handler 并最终发布到 raw-events。
 */
class EtlSchedulerTest {

    private static class RecordingEventBus implements EventBus {
        int count;
        @Override public void publish(String topic, String tenantId, String key, Object payload) { count++; }
        @Override public void subscribe(String topic, Consumer<EventBusMessage> listener) { }
    }

    private static class NoopDlqStore implements DlqStore {
        @Override public void enqueue(DlqEntry entry) { }
        @Override public List<DlqEntry> dueNow(Instant now) { return List.of(); }
        @Override public void update(DlqEntry entry) { }
        @Override public void remove(String id) { }
        @Override public void markExhausted(DlqEntry entry) { }
        @Override public List<DlqEntry> all() { return List.of(); }
        @Override public long count() { return 0; }
        @Override public long exhaustedCount() { return 0; }
    }

    private static class FixedPoller implements Poller {
        private final String type;
        private final List<String> batch;

        FixedPoller(String type, List<String> batch) {
            this.type = type;
            this.batch = batch;
        }

        @Override public boolean supports(String sourceType) { return type.equalsIgnoreCase(sourceType); }
        @Override public List<String> poll(SourceConfigStore.SourceConfig config) { return batch; }
    }

    @Test
    void runBatchPollIngestsEachRecord() {
        InMemorySourceConfigStore configStore = new InMemorySourceConfigStore();
        configStore.register(new SourceConfigStore.SourceConfig("t1", "FILE", true, 30000L, Map.of()));
        configStore.register(new SourceConfigStore.SourceConfig("t2", "SYSLOG", false, null, Map.of()));

        RecordingEventBus bus = new RecordingEventBus();
        EtlRunStore runStore = new InMemoryEtlRunStore();
        EtlHandler handler = new EtlHandler(
                new ParseStage(new ObjectMapper()), new NormalizeStage(), new EnrichStage(
                        new InMemoryAssetStore(), new InMemoryGeoStore(), new InMemoryEventStore()),
                new ValidateStage(), new PublishStage(bus, new NoopDlqStore()), runStore,
                new EtlProperties(30000, false, "inmem", "inmem", 1000)
        );

        Poller filePoller = new FixedPoller("FILE", List.of(
                "{\"eventId\":\"e1\",\"host\":\"h1\"}",
                "{\"eventId\":\"e2\",\"host\":\"h2\"}"
        ));
        // SYSLOG 配置 disabled，即便有 poller 也不应被调用
        Poller syslogPoller = new FixedPoller("SYSLOG", List.of("{\"eventId\":\"should-not-run\"}"));

        EtlScheduler scheduler = new EtlScheduler(configStore, handler, List.of(filePoller, syslogPoller));
        scheduler.runBatchPoll();

        // 2 条 FILE 记录均被 ingest 并发布
        assertThat(bus.count).isEqualTo(2);
        assertThat(runStore.stats().get("total")).isEqualTo(2L);
        assertThat(handler.stats().get("total")).isEqualTo(2L);
    }

    @Test
    void noConfigsNoIngest() {
        InMemorySourceConfigStore configStore = new InMemorySourceConfigStore();
        RecordingEventBus bus = new RecordingEventBus();
        EtlHandler handler = new EtlHandler(
                new ParseStage(new ObjectMapper()), new NormalizeStage(), new EnrichStage(
                        new InMemoryAssetStore(), new InMemoryGeoStore(), new InMemoryEventStore()),
                new ValidateStage(), new PublishStage(bus, new NoopDlqStore()), new InMemoryEtlRunStore(),
                new EtlProperties(30000, false, "inmem", "inmem", 1000)
        );
        EtlScheduler scheduler = new EtlScheduler(configStore, handler, List.of());
        scheduler.runBatchPoll();
        assertThat(bus.count).isZero();
    }
}

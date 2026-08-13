package com.dlp.platform.etl;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.InMemoryAssetStore;
import com.dlp.platform.common.storage.InMemoryDlqStore;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryGeoStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.etl.config.EtlProperties;
import com.dlp.platform.etl.handler.EtlHandler;
import com.dlp.platform.etl.repository.InMemoryEtlRunStore;
import com.dlp.platform.etl.stage.EnrichStage;
import com.dlp.platform.etl.stage.NormalizeStage;
import com.dlp.platform.etl.stage.ParseStage;
import com.dlp.platform.etl.stage.PublishStage;
import com.dlp.platform.etl.stage.ValidateStage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 跨模块交接契约测试（etl-service → raw-events-* Topic）。
 *
 * <p>证明 etl-service 的 {@code PublishStage} 把规范化 {@code TelemetryEvent} 发布到
 * {@link Topics#rawEvents(String)}，供 flink-jobs（Flink CEP 检测 + UEBA 基线）消费。
 * 检测/告警断言已迁至 flink-jobs 的测试；此处只验"交接契约"：正确的 topic、正确的租户、payload 类型。
 */
class EtlStreamHandoffTest {

    private final InMemoryEventBus eventBus = new InMemoryEventBus();
    private final InMemoryDlqStore dlqStore = new InMemoryDlqStore();
    private final EtlHandler etlHandler;

    EtlStreamHandoffTest() {
        etlHandler = new EtlHandler(
                new ParseStage(new ObjectMapper()), new NormalizeStage(), new EnrichStage(
                        new InMemoryAssetStore(), new InMemoryGeoStore(), new InMemoryEventStore()),
                new ValidateStage(), new PublishStage(eventBus, dlqStore), new InMemoryEtlRunStore(),
                new EtlProperties(30000, false, "inmem", "inmem", 1000)
        );
    }

    @AfterEach
    void cleanup() {
        eventBus.clear();
    }

    @Test
    void etlPublishesTelemetryEventToRawEventsFile() {
        etlHandler.ingest(
                "{\"eventId\":\"e-1\",\"host\":\"h1\",\"filePath\":\"/secret.doc\"}",
                "FILE", "t1");

        var history = eventBus.history(Topics.rawEvents(Channel.FILE.getCode()));
        assertThat(history).hasSize(1);
        EventBusMessage msg = history.get(0);
        assertThat(msg.payload()).isInstanceOf(TelemetryEvent.class);
        TelemetryEvent event = (TelemetryEvent) msg.payload();
        assertThat(event.tenantId()).isEqualTo("t1");
        assertThat(event.eventId()).isEqualTo("e-1");
        assertThat(event.channel()).isEqualTo(Channel.FILE);
    }

    @Test
    void normalEventStillPublishedToRawEvents() {
        etlHandler.ingest(
                "{\"eventId\":\"e-2\",\"host\":\"h1\",\"filePath\":\"/normal.doc\"}",
                "FILE", "t1");
        assertThat(eventBus.history(Topics.rawEvents(Channel.FILE.getCode()))).hasSize(1);
    }

    @Test
    void crossTenantEventPublishedUnderItsOwnTenant() {
        etlHandler.ingest(
                "{\"eventId\":\"e-3\",\"host\":\"h1\",\"filePath\":\"/secret.doc\"}",
                "FILE", "t2");

        var history = eventBus.history(Topics.rawEvents(Channel.FILE.getCode()));
        assertThat(history).hasSize(1);
        TelemetryEvent event = (TelemetryEvent) history.get(0).payload();
        assertThat(event.tenantId()).isEqualTo("t2");
    }
}

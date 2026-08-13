package com.dlp.platform.ueba.service;

import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.BaselineUpdate;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.InMemoryTimeSeriesStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.ueba.repository.EntityStore;
import com.dlp.platform.ueba.repository.InMemoryEntityStore;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class BaselineConsumerTest {

    @Test
    void primaryMetricUpdatesEntityBaselineAndTimeseries() {
        InMemoryEventBus bus = new InMemoryEventBus();
        InMemoryEntityStore store = new InMemoryEntityStore();
        InMemoryTimeSeriesStore ts = new InMemoryTimeSeriesStore();
        BaselineConsumer consumer = new BaselineConsumer(bus, store, ts);
        consumer.subscribe();

        BaselineUpdate update = new BaselineUpdate(
                "t1", EntityType.ASSET, "host-1", "event_count", 10, 2, 5, 16, Instant.now());
        bus.publish(Topics.UEBA_BASELINES, "t1", "t1", update);

        EntityStore.StoredEntity e = store.findById("t1", "host-1").orElseThrow();
        assertThat(e.baseline().mean()).isEqualTo(10.0);
        assertThat(e.baseline().stddev()).isEqualTo(2.0);
        assertThat(e.baseline().sampleCount()).isEqualTo(5);
        assertThat(ts.count("t1", "ueba.baseline.asset")).isEqualTo(1);
    }

    @Test
    void nonPrimaryMetricWritesTimeseriesOnlyBaselineUnchanged() {
        InMemoryEventBus bus = new InMemoryEventBus();
        InMemoryEntityStore store = new InMemoryEntityStore();
        InMemoryTimeSeriesStore ts = new InMemoryTimeSeriesStore();
        BaselineConsumer consumer = new BaselineConsumer(bus, store, ts);
        consumer.subscribe();

        // 先 seed 一个实体（带已知 baseline）
        store.put(new EntityStore.StoredEntity("host-1", "t1",
                com.dlp.platform.common.enums.EntityType.ASSET, java.util.Map.of(), 0,
                new com.dlp.platform.common.model.Entity.BehaviorBaseline(99, 0, 1),
                java.util.List.of()));

        BaselineUpdate update = new BaselineUpdate(
                "t1", EntityType.ASSET, "host-1", "distinct_action", 4, 1, 5, 6, Instant.now());
        bus.publish(Topics.UEBA_BASELINES, "t1", "t1", update);

        // 时序写入
        assertThat(ts.count("t1", "ueba.baseline.asset")).isEqualTo(1);
        // 实体 baseline 不被非主度量覆盖（保持 seed 值 99）
        EntityStore.StoredEntity e = store.findById("t1", "host-1").orElseThrow();
        assertThat(e.baseline().mean()).isEqualTo(99.0);
    }
}

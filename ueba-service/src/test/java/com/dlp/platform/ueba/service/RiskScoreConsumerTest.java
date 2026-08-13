package com.dlp.platform.ueba.service;

import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.EntityRiskScoreUpdate;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.InMemoryTimeSeriesStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.ueba.repository.InMemoryEntityStore;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class RiskScoreConsumerTest {

    @Test
    void updatesRiskScoreAndTimeseries() {
        InMemoryEventBus bus = new InMemoryEventBus();
        InMemoryEntityStore store = new InMemoryEntityStore();
        InMemoryTimeSeriesStore ts = new InMemoryTimeSeriesStore();
        RiskScoreConsumer consumer = new RiskScoreConsumer(bus, store, ts);
        consumer.subscribe();

        EntityRiskScoreUpdate update = new EntityRiskScoreUpdate(
                "t1", EntityType.USER, "u-sunqi", 73.5, Instant.now());
        bus.publish(Topics.UEBA_RISK_SCORES, "t1", "t1", update);

        var e = store.findById("t1", "u-sunqi").orElseThrow();
        assertThat(e.riskScore()).isCloseTo(73.5, within(1e-9));
        assertThat(ts.count("t1", "ueba.risk_score.user")).isEqualTo(1);
    }

    @Test
    void clampsOutOfRangeScore() {
        InMemoryEventBus bus = new InMemoryEventBus();
        InMemoryEntityStore store = new InMemoryEntityStore();
        InMemoryTimeSeriesStore ts = new InMemoryTimeSeriesStore();
        RiskScoreConsumer consumer = new RiskScoreConsumer(bus, store, ts);
        consumer.subscribe();

        bus.publish(Topics.UEBA_RISK_SCORES, "t1", "t1",
                new EntityRiskScoreUpdate("t1", EntityType.USER, "u1", 250.0, Instant.now()));
        assertThat(store.findById("t1", "u1").orElseThrow().riskScore()).isEqualTo(100.0);
    }
}

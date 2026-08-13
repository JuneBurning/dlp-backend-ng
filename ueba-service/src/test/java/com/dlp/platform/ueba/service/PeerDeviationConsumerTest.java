package com.dlp.platform.ueba.service;

import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.PeerDeviationUpdate;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.InMemoryTimeSeriesStore;
import com.dlp.platform.common.storage.Topics;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PeerDeviationConsumerTest {

    @Test
    void writesPeerDeviationTimeseries() {
        InMemoryEventBus bus = new InMemoryEventBus();
        InMemoryTimeSeriesStore ts = new InMemoryTimeSeriesStore();
        PeerDeviationConsumer consumer = new PeerDeviationConsumer(bus, ts);
        consumer.subscribe();

        PeerDeviationUpdate update = new PeerDeviationUpdate(
                "t1", EntityType.HOST, "h-db01", "event_count", 50, 10, 75, 2.5, Instant.now());
        bus.publish(Topics.UEBA_PEER_DEVIATIONS, "t1", "t1", update);

        assertThat(ts.count("t1", "ueba.peer_deviation.host")).isEqualTo(1);
    }
}

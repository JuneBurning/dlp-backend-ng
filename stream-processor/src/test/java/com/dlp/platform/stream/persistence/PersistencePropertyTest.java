package com.dlp.platform.stream.persistence;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.stream.StreamTestSupport;
import com.dlp.platform.stream.config.StreamProperties;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property 2：摄取不丢失（Req 14.1/14.5）。
 * 任意已确认（ack）的遥测事件最终必被持久化到目标存储（at-least-once）。
 */
class PersistencePropertyTest {

    @Property(tries = 50)
    void allAckedEvents_persistedAtLeastOnce(@ForAll @IntRange(min = 1, max = 100) int n) {
        StreamTestSupport s = new StreamTestSupport();
        StreamProperties props = s.props(0, 10, 5);
        s.rawConsumer(props);

        for (int i = 0; i < n; i++) {
            TelemetryEvent e = StreamTestSupport.event("t1", Channel.FILE, "e" + i, Map.of("idx", i));
            s.eventBus.publish(Topics.rawEvents("file"), "t1", "t1", e);
        }

        // Property 2：所有 ack 事件均落地，丢失数为 0
        assertThat(s.eventStore.count("t1")).isEqualTo(n);
        for (int i = 0; i < n; i++) {
            assertThat(s.eventStore.findById("t1", "e" + i)).as("eventId=e" + i).isPresent();
        }
    }
}

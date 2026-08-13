package com.dlp.platform.stream.persistence;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.stream.StreamTestSupport;
import com.dlp.platform.stream.config.StreamProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 原始事件消费者测试：at-least-once 持久化（Req 14.1/14.5）与失败入死信（Req 14.3）。
 */
class RawEventConsumerTest {

    private final StreamTestSupport support = new StreamTestSupport();
    private final StreamProperties props = support.props(0, 10, 5);
    private final RawEventConsumer consumer = support.rawConsumer(props);

    @AfterEach
    void cleanup() {
        support.eventBus.clear();
        support.eventStore.clear();
        support.dlqStore.clear();
    }

    private void publish(TelemetryEvent e) {
        support.eventBus.publish(Topics.rawEvents(e.channel().getCode()), e.tenantId(), e.tenantId(), e);
    }

    @Test
    void atLeastOnce_allEventsPersisted() {
        for (int i = 0; i < 5; i++) {
            publish(StreamTestSupport.event("t1", Channel.FILE, "e" + i, Map.of("idx", i)));
        }
        assertThat(support.eventStore.count("t1")).isEqualTo(5);
    }

    @Test
    void failure_eventGoesToDlq() {
        support.eventStore.setFailing(true);
        publish(StreamTestSupport.event("t1", Channel.FILE, "e1", Map.of("x", 1)));
        assertThat(support.eventStore.count("t1")).isZero();
        assertThat(support.dlqStore.count()).isEqualTo(1);
    }

    @Test
    void recovery_retryPersistsAndRemovesFromDlq() {
        support.eventStore.setFailing(true);
        publish(StreamTestSupport.event("t1", Channel.FILE, "e1", Map.of("x", 1)));
        assertThat(support.dlqStore.count()).isEqualTo(1);

        // 存储恢复
        support.eventStore.setFailing(false);
        DlqRetryProcessor retryer = support.dlqRetryer(props);
        int processed = retryer.processDue(Instant.now().plusSeconds(60));

        assertThat(processed).isEqualTo(1);
        assertThat(support.eventStore.count("t1")).isEqualTo(1);
        assertThat(support.dlqStore.count()).isZero();
    }
}

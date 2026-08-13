package com.dlp.platform.stream.persistence;

import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.DlqEntry;
import com.dlp.platform.stream.StreamTestSupport;
import com.dlp.platform.stream.config.StreamProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 死信重试处理器测试：指数退避序列、恢复落地、耗尽告警（Req 14.3/14.4）。
 */
class DlqRetryProcessorTest {

    private final StreamTestSupport support = new StreamTestSupport();

    @AfterEach
    void cleanup() {
        support.eventStore.clear();
        support.dlqStore.clear();
        support.alerter.clear();
    }

    @Test
    void backoffSequence_initial1sDoublingCappedAt60s() {
        DlqRetryProcessor retryer = support.dlqRetryer(new StreamProperties(1000, 60000, 10, 5000));
        assertThat(retryer.backoffMs(1)).isEqualTo(2000);
        assertThat(retryer.backoffMs(2)).isEqualTo(4000);
        assertThat(retryer.backoffMs(3)).isEqualTo(8000);
        assertThat(retryer.backoffMs(5)).isEqualTo(32000);
        assertThat(retryer.backoffMs(6)).isEqualTo(60000); // 64000 被上限 60000 截断
        assertThat(retryer.backoffMs(10)).isEqualTo(60000);
    }

    @Test
    void recovery_persistsAndRemoves() {
        StreamProperties props = support.props(0, 10, 5);
        DlqRetryProcessor retryer = support.dlqRetryer(props);
        TelemetryEvent event = StreamTestSupport.event("t1", com.dlp.platform.common.enums.Channel.FILE, "e1", Map.of());
        support.dlqStore.enqueue(new DlqEntry(UUID.randomUUID().toString(), "raw-events-file", "t1", event,
                0, Instant.now(), Instant.now(), "persist failed"));

        int processed = retryer.processDue(Instant.now());

        assertThat(processed).isEqualTo(1);
        assertThat(support.eventStore.count("t1")).isEqualTo(1);
        assertThat(support.dlqStore.count()).isZero();
    }

    @Test
    void exhausted_alertsAndKeepsInDlq() {
        // 持续故障 + maxAttempts=3 + 退避 0 → 三次重试后耗尽
        StreamProperties props = new StreamProperties(0, 10, 3, 5000);
        DlqRetryProcessor retryer = support.dlqRetryer(props);
        support.eventStore.setFailing(true);
        TelemetryEvent event = StreamTestSupport.event("t1", com.dlp.platform.common.enums.Channel.FILE, "e1", Map.of());
        support.dlqStore.enqueue(new DlqEntry(UUID.randomUUID().toString(), "raw-events-file", "t1", event,
                0, Instant.now(), Instant.now(), "persist failed"));

        Instant now = Instant.now();
        retryer.processDue(now); // 第 1 次：attempts 0→1
        retryer.processDue(now); // 第 2 次：attempts 1→2
        retryer.processDue(now); // 第 3 次：attempts 2→3 → 耗尽

        assertThat(support.dlqStore.exhaustedCount()).isEqualTo(1);
        assertThat(support.dlqStore.count()).isZero();
        assertThat(support.eventStore.count("t1")).isZero();
        assertThat(support.alerter.count()).isEqualTo(1);
    }
}

package com.dlp.platform.common.retention;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.InMemoryEventStore;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property 7：数据保留合规（Req 16.1）。
 * 任一记录的留存时长不超过其所属租户的 Data_Retention_Days；
 * purge 后无超期记录残留。
 */
class RetentionCompliancePropertyTest {

    @Property(tries = 50)
    void purgeRemovesAllExpiredRecords(@ForAll @IntRange(min = 1, max = 3650) int retentionDays) {
        InMemoryEventStore store = new InMemoryEventStore();
        RetentionService service = new RetentionService(store);
        String tenant = "t1";

        // 写入若干事件：部分超期、部分未超期（recent 取当前，远离边界避免 now 取时差异）
        Instant now = Instant.now();
        store.persist(event(tenant, "e-old", now.minus((long) retentionDays + 5, ChronoUnit.DAYS)));
        store.persist(event(tenant, "e-very-old", now.minus((long) retentionDays + 100, ChronoUnit.DAYS)));
        store.persist(event(tenant, "e-recent", now));

        // Property 7：purge 后超期记录数为 0
        long purged = service.purge(tenant, retentionDays);
        assertThat(purged).isEqualTo(2); // 两条超期被清理
        assertThat(service.countExpired(tenant, retentionDays)).isZero();
        // 未超期记录保留
        assertThat(store.count(tenant)).isEqualTo(1);
    }

    private static TelemetryEvent event(String tenant, String eventId, Instant timestamp) {
        return new TelemetryEvent(eventId, tenant, Channel.FILE, timestamp,
                new TelemetryEvent.EventSource("a", "h", "u", "ip"), Map.of(), Map.of());
    }

    @SuppressWarnings("unused")
    private static String uuid() {
        return UUID.randomUUID().toString();
    }
}

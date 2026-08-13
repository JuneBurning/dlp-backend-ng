package com.dlp.platform.common.retention;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.InMemoryEventStore;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 保留与冷热分层服务测试（Req 16.1/16.3/16.4）。
 */
class RetentionServiceTest {

    @Test
    void purge_rangeValidation_rejectsOutOfRange() {
        InMemoryEventStore store = new InMemoryEventStore();
        RetentionService service = new RetentionService(store);
        assertThatThrownBy(() -> service.purge("t1", 0)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.purge("t1", 3651)).isInstanceOf(ValidationException.class);
        // 默认（null）可用
        assertThat(service.purge("t1", null)).isZero();
    }

    @Test
    void migrateToWarm_movesOlderRecords() {
        InMemoryEventStore store = new InMemoryEventStore();
        RetentionService service = new RetentionService(store);
        store.persist(event("t1", "e1", Instant.now().minus(10, ChronoUnit.DAYS)));
        store.persist(event("t1", "e2", Instant.now()));
        long migrated = service.migrateToWarm("t1", 7);
        assertThat(migrated).isEqualTo(1);
        assertThat(service.tierOf("t1", "e1")).isEqualTo("warm");
        assertThat(service.tierOf("t1", "e2")).isEqualTo("hot");
    }

    @Test
    void migrateToCold_requiresWarmGreaterThanHot() {
        InMemoryEventStore store = new InMemoryEventStore();
        RetentionService service = new RetentionService(store);
        // warm(7) <= hot(7) → 拒绝（Req 16.4）
        assertThatThrownBy(() -> service.migrateToCold("t1", 7, 7)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.migrateToCold("t1", 30, 7)).isInstanceOf(ValidationException.class);
        // warm > hot → 正常
        store.persist(event("t1", "e1", Instant.now().minus(40, ChronoUnit.DAYS)));
        long migrated = service.migrateToCold("t1", 7, 30);
        assertThat(migrated).isEqualTo(1);
        assertThat(service.tierOf("t1", "e1")).isEqualTo("cold");
    }

    private static TelemetryEvent event(String tenant, String id, Instant ts) {
        return new TelemetryEvent(id, tenant, Channel.FILE, ts,
                new TelemetryEvent.EventSource("a", "h", "u", "ip"), Map.of(), Map.of());
    }
}

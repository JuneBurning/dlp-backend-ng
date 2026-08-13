package com.dlp.platform.common.storage;

import com.dlp.platform.common.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 时序存储隔离 + 写入边界 tenantId 校验测试（Req 13.5/16）。
 */
class TimeSeriesStoreTest {

    @Test
    void timeSeries_isolatedByTenant() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        store.write("t1", "events", Map.of("eventId", "e1"), Instant.now());
        store.write("t1", "events", Map.of("eventId", "e2"), Instant.now());
        store.write("t2", "events", Map.of("eventId", "e3"), Instant.now());
        assertThat(store.count("t1", "events")).isEqualTo(2);
        assertThat(store.count("t2", "events")).isEqualTo(1);
        // t1 不应见到 t2 的数据
        assertThat(store.points("t1", "events")).hasSize(2).noneMatch(p -> "e3".equals(p.get("eventId")));
    }

    @Test
    void writeBoundary_nullTenantId_rejected() {
        InMemoryEventBus bus = new InMemoryEventBus();
        InMemoryObjectStore objects = new InMemoryObjectStore();
        // EventBus.publish 缺失 tenantId → 拒绝
        assertThatThrownBy(() -> bus.publish("topic", null, "k", "payload"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> bus.publish("topic", "  ", "k", "payload"))
                .isInstanceOf(ValidationException.class);
        // ObjectStore.put 缺失 tenantId → 拒绝
        assertThatThrownBy(() -> objects.put(null, "k", new byte[]{1}))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> objects.put("  ", "k", new byte[]{1}))
                .isInstanceOf(ValidationException.class);
    }
}

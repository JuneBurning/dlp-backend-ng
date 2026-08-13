package com.dlp.platform.common.storage;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link InMemoryEventStore} 单元测试：persist（failing 返回 false）/检索过滤（channel/from/to/text）/
 * findById/purgeOlderThan/migrateOlderThan（分层变更 + migrationFailing 抛异常）/tierOf/countByTier/清空。
 * 该类同时实现 EventSink + EventSearchStore + RetentionStore。
 */
class InMemoryEventStoreTest {

    private static TelemetryEvent event(String id, String tenant, Channel channel, Instant ts,
                                       String host, String user, Map<String, Object> payload,
                                       Map<String, String> labels) {
        return new TelemetryEvent(id, tenant, channel, ts,
                new TelemetryEvent.EventSource("agent-1", host, user, "10.0.0.1"),
                payload == null ? Map.of() : payload,
                labels == null ? Map.of() : labels);
    }

    @Test
    void persistReturnsTrueAndIndexes() {
        InMemoryEventStore store = new InMemoryEventStore();
        TelemetryEvent e = event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"),
                "host-1", "alice", Map.of(), Map.of());
        assertThat(store.persist(e)).isTrue();
        assertThat(store.findById("t1", "e-1")).contains(e);
        assertThat(store.count("t1")).isEqualTo(1);
        assertThat(store.tierOf("t1", "e-1")).isEqualTo("hot");
    }

    @Test
    void persistFailingReturnsFalse() {
        InMemoryEventStore store = new InMemoryEventStore();
        store.setFailing(true);
        TelemetryEvent e = event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"),
                "h", "u", Map.of(), Map.of());
        assertThat(store.persist(e)).isFalse();
        assertThat(store.count("t1")).isZero();
    }

    @Test
    void persistBlankTenantIdThrows() {
        InMemoryEventStore store = new InMemoryEventStore();
        assertThatThrownBy(() -> event("e-1", " ", Channel.FILE, Instant.now(), "h", "u", Map.of(), Map.of()))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
    }

    @Test
    void searchFiltersByChannel() {
        InMemoryEventStore store = new InMemoryEventStore();
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.persist(event("e-2", "t1", Channel.EMAIL, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.persist(event("e-3", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));

        Page<TelemetryEvent> res = store.search("t1",
                new EventQuery(Channel.FILE, null, null, null), PageRequest.defaults());
        assertThat(res.getData()).extracting(TelemetryEvent::eventId).containsExactlyInAnyOrder("e-1", "e-3");
        assertThat(res.getTotalCount()).isEqualTo(2);
    }

    @Test
    void searchFiltersByFromAndTo() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant a = Instant.parse("2026-01-01T00:00:00Z");
        Instant b = Instant.parse("2026-01-01T02:00:00Z");
        Instant c = Instant.parse("2026-01-01T04:00:00Z");
        store.persist(event("e-a", "t1", Channel.FILE, a, "h", "u", Map.of(), Map.of()));
        store.persist(event("e-b", "t1", Channel.FILE, b, "h", "u", Map.of(), Map.of()));
        store.persist(event("e-c", "t1", Channel.FILE, c, "h", "u", Map.of(), Map.of()));

        // from=a to=c：[a, c] 含两端
        Page<TelemetryEvent> res = store.search("t1",
                new EventQuery(null, a, c, null), PageRequest.defaults());
        assertThat(res.getData()).extracting(TelemetryEvent::eventId)
                .containsExactlyInAnyOrder("e-a", "e-b", "e-c");
    }

    @Test
    void searchFiltersByTextInPayloadAndLabels() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        store.persist(event("e-1", "t1", Channel.FILE, t, "host-1", "alice",
                Map.of("action", "READ", "file", "secret.txt"), Map.of("env", "prod")));
        store.persist(event("e-2", "t1", Channel.FILE, t, "host-2", "bob",
                Map.of("action", "WRITE"), Map.of()));

        // 文本在 payload value 命中
        assertThat(store.search("t1", new EventQuery(null, null, null, "secret"),
                PageRequest.defaults()).getData()).extracting(TelemetryEvent::eventId).containsExactly("e-1");
        // 文本在 payload key 命中
        assertThat(store.search("t1", new EventQuery(null, null, null, "action"),
                PageRequest.defaults()).getTotalCount()).isEqualTo(2);
        // 文本在 labels value 命中
        assertThat(store.search("t1", new EventQuery(null, null, null, "prod"),
                PageRequest.defaults()).getTotalCount()).isEqualTo(1);
        // 文本在 source.host 命中（大小写不敏感）
        assertThat(store.search("t1", new EventQuery(null, null, null, "HOST-1"),
                PageRequest.defaults()).getTotalCount()).isEqualTo(1);
    }

    @Test
    void searchFiltersByTextBlankIsNoop() {
        InMemoryEventStore store = new InMemoryEventStore();
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        // 空白文本 → 不过滤
        assertThat(store.search("t1", new EventQuery(null, null, null, "  "),
                PageRequest.defaults()).getTotalCount()).isEqualTo(1);
    }

    @Test
    void searchResultsSortedByTimestampDesc() {
        InMemoryEventStore store = new InMemoryEventStore();
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.persist(event("e-2", "t1", Channel.FILE, Instant.parse("2026-01-02T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.persist(event("e-3", "t1", Channel.FILE, Instant.parse("2026-01-01T12:00:00Z"), "h", "u", Map.of(), Map.of()));

        Page<TelemetryEvent> res = store.search("t1",
                new EventQuery(null, null, null, null), PageRequest.defaults());
        assertThat(res.getData()).extracting(TelemetryEvent::eventId)
                .containsExactly("e-2", "e-3", "e-1");
    }

    @Test
    void searchPaginates() {
        InMemoryEventStore store = new InMemoryEventStore();
        for (int i = 0; i < 5; i++) {
            store.persist(event("e-" + i, "t1", Channel.FILE,
                    Instant.parse("2026-01-0" + (i + 1) + "T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        }
        // 时间倒序：e-4, e-3, e-2, e-1, e-0。page=2 size=2 → e-2, e-1
        Page<TelemetryEvent> res = store.search("t1",
                new EventQuery(null, null, null, null), PageRequest.of(2, 2));
        assertThat(res.getData()).extracting(TelemetryEvent::eventId).containsExactly("e-2", "e-1");
        assertThat(res.getTotalCount()).isEqualTo(5);
    }

    @Test
    void searchIsTenantIsolated() {
        InMemoryEventStore store = new InMemoryEventStore();
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.persist(event("e-2", "t2", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));

        assertThat(store.search("t1", new EventQuery(null, null, null, null), PageRequest.defaults())
                .getTotalCount()).isEqualTo(1);
        assertThat(store.search("t2", new EventQuery(null, null, null, null), PageRequest.defaults())
                .getTotalCount()).isEqualTo(1);
        assertThat(store.findById("t1", "e-2")).isEmpty();
    }

    @Test
    void findByIdMissingReturnsEmpty() {
        InMemoryEventStore store = new InMemoryEventStore();
        assertThat(store.findById("t1", "absent")).isEmpty();
    }

    @Test
    void purgeOlderThanRemovesAndReturnsCount() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant cutoff = Instant.parse("2026-01-02T00:00:00Z");
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.persist(event("e-2", "t1", Channel.FILE, Instant.parse("2026-01-03T00:00:00Z"), "h", "u", Map.of(), Map.of()));

        long purged = store.purgeOlderThan("t1", cutoff);
        assertThat(purged).isEqualTo(1);
        assertThat(store.count("t1")).isEqualTo(1);
        assertThat(store.findById("t1", "e-1")).isEmpty();
        assertThat(store.findById("t1", "e-2")).isPresent();
    }

    @Test
    void purgeOlderThanIsTenantScoped() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant cutoff = Instant.parse("2026-01-02T00:00:00Z");
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.persist(event("e-1", "t2", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));

        assertThat(store.purgeOlderThan("t1", cutoff)).isEqualTo(1);
        assertThat(store.count("t2")).isEqualTo(1);
    }

    @Test
    void migrateOlderThanChangesTier() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant cutoff = Instant.parse("2026-01-02T00:00:00Z");
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.persist(event("e-2", "t1", Channel.FILE, Instant.parse("2026-01-03T00:00:00Z"), "h", "u", Map.of(), Map.of()));

        long migrated = store.migrateOlderThan("t1", cutoff, "warm");
        assertThat(migrated).isEqualTo(1);
        assertThat(store.tierOf("t1", "e-1")).isEqualTo("warm");
        assertThat(store.tierOf("t1", "e-2")).isEqualTo("hot");
        assertThat(store.countByTier("t1", "warm")).isEqualTo(1);
        assertThat(store.countByTier("t1", "hot")).isEqualTo(1);
    }

    @Test
    void migrateOlderThanFailingThrows() {
        InMemoryEventStore store = new InMemoryEventStore();
        store.setMigrationFailing(true);
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        assertThatThrownBy(() -> store.migrateOlderThan("t1", Instant.parse("2026-01-02T00:00:00Z"), "warm"))
                .isInstanceOf(IllegalStateException.class);
        // tier 未变更
        assertThat(store.tierOf("t1", "e-1")).isEqualTo("hot");
    }

    @Test
    void tierOfMissingDefaultsToHot() {
        InMemoryEventStore store = new InMemoryEventStore();
        assertThat(store.tierOf("t1", "absent")).isEqualTo("hot");
    }

    @Test
    void countByTierIsTenantScoped() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant cutoff = Instant.parse("2026-01-02T00:00:00Z");
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.persist(event("e-1", "t2", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.migrateOlderThan("t1", cutoff, "cold");
        store.migrateOlderThan("t2", cutoff, "warm");

        assertThat(store.countByTier("t1", "cold")).isEqualTo(1);
        assertThat(store.countByTier("t1", "warm")).isZero();
        assertThat(store.countByTier("t2", "warm")).isEqualTo(1);
    }

    @Test
    void countOlderThanCountsEligible() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant cutoff = Instant.parse("2026-01-02T00:00:00Z");
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.persist(event("e-2", "t1", Channel.FILE, Instant.parse("2026-01-03T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        assertThat(store.countOlderThan("t1", cutoff)).isEqualTo(1);
    }

    @Test
    void clearRemovesEventsAndTiersAndResetsFlags() {
        InMemoryEventStore store = new InMemoryEventStore();
        store.setFailing(true);
        store.setMigrationFailing(true);
        store.persist(event("e-1", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of()));
        store.clear();

        assertThat(store.count("t1")).isZero();
        assertThat(store.findById("t1", "e-1")).isEmpty();
        // clear 复位失败标志 → persist 与 migrate 可正常工作
        TelemetryEvent e = event("e-2", "t1", Channel.FILE, Instant.parse("2026-01-01T00:00:00Z"), "h", "u", Map.of(), Map.of());
        assertThat(store.persist(e)).isTrue();
        assertThat(store.migrateOlderThan("t1", Instant.parse("2026-01-02T00:00:00Z"), "warm")).isEqualTo(1);
        assertThat(store.tierOf("t1", "e-2")).isEqualTo("warm");
    }
}

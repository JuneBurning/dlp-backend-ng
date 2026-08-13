package com.dlp.platform.common.storage.opensearch;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.RetentionStore;
import org.apache.hc.core5.http.HttpHost;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.mapping.Property;
import org.opensearch.client.opensearch._types.mapping.TypeMapping;
import org.opensearch.client.opensearch.indices.CreateIndexRequest;
import org.opensearch.client.transport.OpenSearchTransport;
import org.opensearch.client.transport.httpclient5.ApacheHttpClient5TransportBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link OpenSearchEventStore} 作为 {@link RetentionStore} 对真实 OpenSearch 的端到端验证
 *（design.md §6.5 清理/降冷）。仅当 {@code RETENTION_E2E=true} 时运行（OpenSearch 镜像未缓存）。
 */
@Testcontainers(disabledWithoutDocker = true)
@EnabledIfEnvironmentVariable(named = "RETENTION_E2E", matches = "true")
class OpenSearchEventStoreRetentionE2ETest {

    private static final String INDEX = "retention-events-test";
    private static final String TENANT = "t1";

    @Container
    static final GenericContainer<?> os = new GenericContainer<>("opensearchproject/opensearch:2.11.0")
            .withEnv("discovery.type", "single-node")
            .withEnv("plugins.security.disabled", "true")
            .withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forPort(9200)
                    .forStatusCodeMatching(c -> c >= 200 && c < 500)
                    .withStartupTimeout(Duration.ofMinutes(3)));

    private OpenSearchEventStore store;

    private OpenSearchEventStore store() throws Exception {
        HttpHost host = new HttpHost("http", os.getHost(), os.getMappedPort(9200));
        OpenSearchTransport transport = ApacheHttpClient5TransportBuilder.builder(host).build();
        OpenSearchClient client = new OpenSearchClient(transport);
        // 建索引（含 tier keyword 映射，镜像 OpenSearchConfiguration.initEventIndex）
        if (!client.indices().exists(e -> e.index(INDEX)).value()) {
            TypeMapping mapping = new TypeMapping.Builder()
                    .properties("event_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("tenant_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("channel", Property.of(p -> p.keyword(k -> k)))
                    .properties("timestamp", Property.of(p -> p.date(d -> d)))
                    .properties("tier", Property.of(p -> p.keyword(k -> k)))
                    .build();
            client.indices().create(new CreateIndexRequest.Builder().index(INDEX).mappings(mapping).build());
        }
        store = new OpenSearchEventStore(client, INDEX);
        return store;
    }

    private void refresh(OpenSearchClient client) throws Exception {
        client.indices().refresh(r -> r.index(INDEX));
    }

    private TelemetryEvent event(String id, Instant ts) {
        return new TelemetryEvent(id, TENANT, Channel.FILE, ts,
                new TelemetryEvent.EventSource("a", "h", "u", "ip"), Map.of(), Map.of());
    }

    @Test
    void countPurgeAndMigrateByTimestamp() throws Exception {
        OpenSearchEventStore store = store();
        OpenSearchClient client = store.getClientForTest();
        Instant now = Instant.now();
        store.persist(event("e-recent", now));
        store.persist(event("e-2d", now.minus(2, ChronoUnit.DAYS)));
        store.persist(event("e-5d", now.minus(5, ChronoUnit.DAYS)));
        refresh(client);

        Instant cutoff = now.minus(1, ChronoUnit.DAYS);
        // 超期 = 2d + 5d（recent 未超期）
        assertThat(store.countOlderThan(TENANT, cutoff)).isEqualTo(2);

        // 降冷迁移超期 → tier=warm
        assertThat(store.migrateOlderThan(TENANT, cutoff, "warm")).isEqualTo(2);
        refresh(client);
        assertThat(store.tierOf(TENANT, "e-2d")).isEqualTo("warm");
        assertThat(store.tierOf(TENANT, "e-recent")).isEqualTo("hot");
        assertThat(store.countByTier(TENANT, "warm")).isEqualTo(2);
        assertThat(store.countByTier(TENANT, "hot")).isEqualTo(1);

        // 清理超期 → 删除 2 条
        assertThat(store.purgeOlderThan(TENANT, cutoff)).isEqualTo(2);
        refresh(client);
        assertThat(store.countOlderThan(TENANT, cutoff)).isZero();
        assertThat(store.countByTier(TENANT, "warm")).isZero();
    }

    @Test
    void tierOfMissingReturnsHot() throws Exception {
        OpenSearchEventStore store = store();
        assertThat(store.tierOf(TENANT, "no-such-event")).isEqualTo("hot");
    }
}

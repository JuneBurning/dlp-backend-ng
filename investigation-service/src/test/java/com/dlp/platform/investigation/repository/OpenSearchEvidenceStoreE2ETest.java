package com.dlp.platform.investigation.repository;

import com.dlp.platform.common.model.Evidence;
import com.dlp.platform.common.storage.opensearch.OpenSearchProperties;
import org.apache.hc.core5.http.HttpHost;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.transport.OpenSearchTransport;
import org.opensearch.client.transport.httpclient5.ApacheHttpClient5TransportBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link OpenSearchEvidenceStore} 对真实 OpenSearch 的端到端验证（design.md §3.9：调查依赖 OpenSearch）。
 * 仅当 {@code INVESTIGATION_E2E=true} 时运行（OpenSearch 镜像未缓存，避免常规套件拉取阻塞）。
 * 用 GenericContainer 承载 opensearch 镜像（testcontainers-bom 未管理 opensearch 模块）。
 */
@Testcontainers(disabledWithoutDocker = true)
@EnabledIfEnvironmentVariable(named = "INVESTIGATION_E2E", matches = "true")
class OpenSearchEvidenceStoreE2ETest {

    @Container
    static final GenericContainer<?> os = new GenericContainer<>("opensearchproject/opensearch:2.11.0")
            .withEnv("discovery.type", "single-node")
            .withEnv("plugins.security.disabled", "true")
            .withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forPort(9200)
                    .forStatusCodeMatching(code -> code >= 200 && code < 500)
                    .withStartupTimeout(Duration.ofMinutes(3)));

    private OpenSearchClient client() {
        HttpHost host = new HttpHost("http", os.getHost(), os.getMappedPort(9200));
        OpenSearchTransport transport = ApacheHttpClient5TransportBuilder.builder(host).build();
        return new OpenSearchClient(transport);
    }

    private OpenSearchProperties props() {
        OpenSearchProperties props = new OpenSearchProperties();
        props.setScheme("http");
        props.setAutoInitIndex(true);
        return props;
    }

    @Test
    void putFindByIdAndByCaseRoundTrips() {
        OpenSearchEvidenceStore store = new OpenSearchEvidenceStore(client(), props());
        Evidence ev = new Evidence("ev-1", "case-1", "t1", "t1/ev-1",
                "abc123", true, Instant.parse("2026-12-31T00:00:00Z"));
        store.put(ev);

        assertThat(store.exists("t1", "ev-1")).isTrue();
        assertThat(store.exists("t2", "ev-1")).isFalse();
        Evidence got = store.findById("t1", "ev-1").orElseThrow();
        assertThat(got.caseId()).isEqualTo("case-1");
        assertThat(got.objectRef()).isEqualTo("t1/ev-1");
        assertThat(got.hash()).isEqualTo("abc123");
        assertThat(got.wormLocked()).isTrue();

        List<Evidence> byCase = store.findByCase("t1", "case-1");
        assertThat(byCase).hasSize(1);
        assertThat(store.findByCase("t1", "no-case")).isEmpty();
    }

    @Test
    void markCompromisedPersistsAndIsReadable() {
        OpenSearchEvidenceStore store = new OpenSearchEvidenceStore(client(), props());
        Evidence ev = new Evidence("ev-2", "case-2", "t1", "t1/ev-2",
                "deadbeef", false, null);
        store.put(ev);
        assertThat(store.isCompromised("t1", "ev-2")).isFalse();

        store.markCompromised("t1", "ev-2");

        assertThat(store.isCompromised("t1", "ev-2")).isTrue();
        // 元数据其余字段保持不变
        Evidence got = store.findById("t1", "ev-2").orElseThrow();
        assertThat(got.hash()).isEqualTo("deadbeef");
    }
}

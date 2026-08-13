package com.dlp.platform.audit.repository;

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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link OpenSearchExportJobStore} 对真实 OpenSearch 的端到端验证（design.md §3.3：审计依赖 OpenSearch）。
 * 仅当 {@code AUDIT_E2E=true} 时运行（OpenSearch 镜像未缓存，避免常规套件拉取阻塞）。
 * 用 GenericContainer（核心 testcontainers 依赖）承载 opensearch 镜像，避免 testcontainers-bom 未管理 opensearch 模块的版本问题。
 */
@Testcontainers(disabledWithoutDocker = true)
@EnabledIfEnvironmentVariable(named = "AUDIT_E2E", matches = "true")
class OpenSearchExportJobStoreE2ETest {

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
    void createAndGetRoundTripsThroughRealOpenSearch() {
        OpenSearchExportJobStore store = new OpenSearchExportJobStore(client(), props());

        String jobId = store.create("t1", "file");
        Optional<ExportJobStore.ExportJob> job = store.get(jobId);

        assertThat(job).isPresent();
        assertThat(job.get().jobId()).isEqualTo(jobId);
        assertThat(job.get().tenantId()).isEqualTo("t1");
        assertThat(job.get().channel()).isEqualTo("file");
        assertThat(job.get().status()).isEqualTo("pending");
        assertThat(job.get().createdAt()).isNotNull();
    }

    @Test
    void getMissingReturnsEmpty() {
        OpenSearchExportJobStore store = new OpenSearchExportJobStore(client(), props());
        assertThat(store.get("no-such-job")).isEmpty();
    }
}

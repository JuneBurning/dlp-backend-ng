package com.dlp.platform.aidr.repository;

import com.dlp.platform.aidr.domain.AccessLog;
import com.dlp.platform.aidr.domain.AiApp;
import com.dlp.platform.common.storage.opensearch.OpenSearchProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link OpenSearchAidrStore} 对真实 OpenSearch 的端到端验证（design.md §3.10：aidr 访问日志走 ES）。
 * 仅当 {@code AIDR_E2E=true} 时运行（OpenSearch 镜像未缓存，避免常规套件拉取阻塞）。
 * 用 GenericContainer 承载 opensearch 镜像（testcontainers-bom 未管理 opensearch 模块）。
 */
@Testcontainers(disabledWithoutDocker = true)
@EnabledIfEnvironmentVariable(named = "AIDR_E2E", matches = "true")
class OpenSearchAidrStoreE2ETest {

    @Container
    static final GenericContainer<?> os = new GenericContainer<>("opensearchproject/opensearch:2.11.0")
            .withEnv("discovery.type", "single-node")
            .withEnv("plugins.security.disabled", "true")
            .withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forPort(9200)
                    .forStatusCodeMatching(code -> code >= 200 && code < 500)
                    .withStartupTimeout(Duration.ofMinutes(3)));

    private OpenSearchAidrStore store() {
        HttpHost host = new HttpHost("http", os.getHost(), os.getMappedPort(9200));
        OpenSearchTransport transport = ApacheHttpClient5TransportBuilder.builder(host).build();
        OpenSearchClient client = new OpenSearchClient(transport);
        OpenSearchProperties props = new OpenSearchProperties();
        props.setScheme("http");
        props.setAutoInitIndex(true);
        return new OpenSearchAidrStore(client, props, new ObjectMapper());
    }

    @Test
    void putAndFindAppsIsolatesByTenant() {
        OpenSearchAidrStore store = store();
        store.putApp(new AiApp("app-1", "t1", "ChatGPT", "chat"));
        store.putApp(new AiApp("app-2", "t1", "Copilot", "code"));
        store.putApp(new AiApp("app-3", "t2", "Other", "chat"));

        List<AiApp> t1 = store.findApps("t1");
        assertThat(t1).hasSize(2);
        assertThat(t1).extracting(AiApp::appId).contains("app-1", "app-2");
        assertThat(store.findApps("t2")).hasSize(1);
        assertThat(store.findApps("t3")).isEmpty();
    }

    @Test
    void putAndFindLogsSortedByTimestampDesc() {
        OpenSearchAidrStore store = store();
        Instant base = Instant.parse("2026-01-01T00:00:00Z");
        store.putLog(new AccessLog("l-1", "t1", "app-1", base, Map.of("status", "ok")));
        store.putLog(new AccessLog("l-2", "t1", "app-1", base.plusSeconds(60), Map.of("status", "err")));
        store.putLog(new AccessLog("l-3", "t2", "app-1", base, Map.of()));

        List<AccessLog> logs = store.findLogs("t1");
        assertThat(logs).hasSize(2);
        assertThat(logs.get(0).logId()).isEqualTo("l-2"); // 更晚的在前
        assertThat(logs.get(1).logId()).isEqualTo("l-1");
        assertThat(logs.get(0).fields()).containsEntry("status", "err");
        assertThat(store.findLogs("t2")).hasSize(1);
    }
}

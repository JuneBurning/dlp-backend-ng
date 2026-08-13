package com.dlp.platform.common.storage.opensearch;

import com.dlp.platform.common.storage.AlertStore;
import org.apache.hc.client5.http.auth.AuthScope;
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials;
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider;
import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.ClientTlsStrategyBuilder;
import org.apache.hc.client5.http.ssl.NoopHostnameVerifier;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.reactor.ssl.TlsDetails;
import org.apache.hc.core5.ssl.SSLContextBuilder;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.mapping.Property;
import org.opensearch.client.opensearch._types.mapping.TypeMapping;
import org.opensearch.client.opensearch.indices.CreateIndexRequest;
import org.opensearch.client.transport.OpenSearchTransport;
import org.opensearch.client.transport.httpclient5.ApacheHttpClient5TransportBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.net.ssl.SSLContext;
import java.io.IOException;

/**
 * OpenSearch 接入配置。仅当 {@code dlp.search.provider=opensearch} 时启用，
 * 覆盖 platform-common 默认的 InMemoryAlertStore。
 */
@Configuration
@EnableConfigurationProperties(OpenSearchProperties.class)
@ConditionalOnProperty(prefix = "dlp.search", name = "provider", havingValue = "opensearch")
public class OpenSearchConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OpenSearchConfiguration.class);

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(OpenSearchTransport.class)
    public OpenSearchTransport openSearchTransport(OpenSearchProperties props) {
        HttpHost host = new HttpHost(props.getScheme(), props.getHost(), props.getPort());
        BasicCredentialsProvider credentials = new BasicCredentialsProvider();
        credentials.setCredentials(new AuthScope(host),
                new UsernamePasswordCredentials(props.getUsername(), props.getPassword().toCharArray()));

        ApacheHttpClient5TransportBuilder builder = ApacheHttpClient5TransportBuilder.builder(host);
        builder.setHttpClientConfigCallback(httpClientBuilder -> {
            httpClientBuilder.setDefaultCredentialsProvider(credentials);
            if ("https".equalsIgnoreCase(props.getScheme()) && props.isTrustSelfSigned()) {
                try {
                    SSLContext sslContext = SSLContextBuilder.create()
                            .loadTrustMaterial(null, (chains, authType) -> true).build();
                    var tlsStrategy = ClientTlsStrategyBuilder.create()
                            .setSslContext(sslContext)
                            .setHostnameVerifier(NoopHostnameVerifier.INSTANCE)
                            .setTlsDetailsFactory(sslEngine -> new TlsDetails(sslEngine.getSession(),
                                    sslEngine.getApplicationProtocol()))
                            .build();
                    var connManager = PoolingAsyncClientConnectionManagerBuilder.create()
                            .setTlsStrategy(tlsStrategy).build();
                    httpClientBuilder.setConnectionManager(connManager);
                } catch (Exception e) {
                    throw new OpenSearchStoreException("配置 OpenSearch TLS 失败", e);
                }
            }
            return httpClientBuilder;
        });
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean(OpenSearchClient.class)
    public OpenSearchClient openSearchClient(OpenSearchTransport transport, OpenSearchProperties props) {
        OpenSearchClient client = new OpenSearchClient(transport);
        if (props.isAutoInitIndex()) {
            initIndex(client, props.getAlertIndex());
        }
        log.info("OpenSearch 客户端就绪 {}://{}:{} index={}",
                props.getScheme(), props.getHost(), props.getPort(), props.getAlertIndex());
        return client;
    }

    @Bean
    @ConditionalOnMissingBean(AlertStore.class)
    public AlertStore openSearchAlertStore(OpenSearchClient client, OpenSearchProperties props) {
        return new OpenSearchAlertStore(client, props.getAlertIndex());
    }

    /**
     * OpenSearch 资产富化存储（AssetStore 真实实现）。
     * 仅当 {@code dlp.asset.provider=opensearch} 时注册，覆盖默认 {@code InMemoryAssetStore}。
     */
    @Bean
    @ConditionalOnMissingBean(com.dlp.platform.common.storage.AssetStore.class)
    @ConditionalOnProperty(prefix = "dlp.asset", name = "provider", havingValue = "opensearch")
    public com.dlp.platform.common.storage.AssetStore openSearchAssetStore(OpenSearchClient client, OpenSearchProperties props) {
        if (props.isAutoInitIndex()) {
            initAssetIndex(client, props.getAssetIndex());
        }
        return new OpenSearchAssetStore(client, props.getAssetIndex());
    }

    /**
     * OpenSearch 遥测事件存储（EventSink + EventSearchStore 同一实例）。
     * 仅当未被其它 EventSink/EventSearchStore Bean 覆盖时注册。
     */
    /**
     * OpenSearch 遥测事件存储（EventSink + EventSearchStore）。opt-in：仅当
     * {@code dlp.search.event-store=opensearch} 时注册并标 @Primary，供 audit/investigation 独立服务使用。
     * dlp-center 合并运行时的事件写读在同一 JVM 内存管线，故默认不启用（保持 InMemoryEventStore）。
     */
    @Bean
    @org.springframework.context.annotation.Primary
    @ConditionalOnProperty(prefix = "dlp.search", name = "event-store", havingValue = "opensearch")
    public OpenSearchEventStore openSearchEventStore(OpenSearchClient client, OpenSearchProperties props) {
        if (props.isAutoInitIndex()) {
            initEventIndex(client, props.getEventIndex());
        }
        return new OpenSearchEventStore(client, props.getEventIndex());
    }

    private void initIndex(OpenSearchClient client, String index) {
        try {
            boolean exists = client.indices().exists(e -> e.index(index)).value();
            if (exists) {
                return;
            }
            TypeMapping mapping = new TypeMapping.Builder()
                    .properties("alert_id", p -> p.text(t -> t.fields("keyword", f -> f.keyword(k -> k))))
                    .properties("tenant_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("rule_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("severity", Property.of(p -> p.keyword(k -> k)))
                    .properties("status", Property.of(p -> p.keyword(k -> k)))
                    .properties("domain", Property.of(p -> p.keyword(k -> k)))
                    .properties("risk_score", Property.of(p -> p.double_(d -> d)))
                    .properties("related_event_ids", Property.of(p -> p.keyword(k -> k)))
                    .build();
            CreateIndexRequest req = new CreateIndexRequest.Builder()
                    .index(index)
                    .mappings(mapping)
                    .build();
            client.indices().create(req);
            log.info("OpenSearch 索引已创建 index={}", index);
        } catch (IOException e) {
            throw new OpenSearchStoreException("初始化 OpenSearch 索引失败: " + index, e);
        }
    }

    private void initEventIndex(OpenSearchClient client, String index) {
        try {
            boolean exists = client.indices().exists(e -> e.index(index)).value();
            if (exists) {
                return;
            }
            TypeMapping mapping = new TypeMapping.Builder()
                    .properties("event_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("tenant_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("channel", Property.of(p -> p.keyword(k -> k)))
                    .properties("timestamp", Property.of(p -> p.date(d -> d)))
                    .properties("tier", Property.of(p -> p.keyword(k -> k)))
                    .build();
            CreateIndexRequest req = new CreateIndexRequest.Builder()
                    .index(index)
                    .mappings(mapping)
                    .build();
            client.indices().create(req);
            log.info("OpenSearch 事件索引已创建 index={}", index);
        } catch (IOException e) {
            throw new OpenSearchStoreException("初始化 OpenSearch 事件索引失败: " + index, e);
        }
    }

    private void initAssetIndex(OpenSearchClient client, String index) {
        try {
            boolean exists = client.indices().exists(e -> e.index(index)).value();
            if (exists) {
                return;
            }
            TypeMapping mapping = new TypeMapping.Builder()
                    .properties("asset_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("tenant_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("hostname", p -> p.text(t -> t.fields("keyword", f -> f.keyword(k -> k))))
                    .properties("ip", Property.of(p -> p.ip(i -> i)))
                    .properties("user", p -> p.text(t -> t.fields("keyword", f -> f.keyword(k -> k))))
                    .properties("owner", Property.of(p -> p.keyword(k -> k)))
                    .properties("department", Property.of(p -> p.keyword(k -> k)))
                    .properties("criticality", Property.of(p -> p.keyword(k -> k)))
                    .properties("os", Property.of(p -> p.keyword(k -> k)))
                    .properties("location", Property.of(p -> p.keyword(k -> k)))
                    .build();
            CreateIndexRequest req = new CreateIndexRequest.Builder()
                    .index(index)
                    .mappings(mapping)
                    .build();
            client.indices().create(req);
            log.info("OpenSearch 资产索引已创建 index={}", index);
        } catch (IOException e) {
            throw new OpenSearchStoreException("初始化 OpenSearch 资产索引失败: " + index, e);
        }
    }
}

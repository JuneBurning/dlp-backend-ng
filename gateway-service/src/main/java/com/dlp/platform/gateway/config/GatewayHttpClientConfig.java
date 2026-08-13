package com.dlp.platform.gateway.config;

import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.util.concurrent.TimeUnit;

/**
 * 转发用 HTTP 客户端装配（生产级）。用 Apache HttpClient5 连接池 + connect/read 超时
 * 构建 {@link RestClient}，替代原 {@code new RestTemplate()}（无超时/无连接池/无 keep-alive）。
 *
 * <p>超时与连接池参数取自 {@link GatewayProperties}，默认在 record 紧凑构造中兜底。
 */
@Configuration
public class GatewayHttpClientConfig {

    @Bean
    public RestClient gatewayRestClient(GatewayProperties props) {
        Timeout connect = Timeout.ofMilliseconds(props.forwardConnectTimeoutMillis());
        Timeout read = Timeout.ofMilliseconds(props.forwardReadTimeoutMillis());

        // 连接级配置：connect 超时 + socket 读超时 + 空闲校验
        ConnectionConfig connConfig = ConnectionConfig.custom()
                .setConnectTimeout(connect)
                .setSocketTimeout(read)
                .setTimeToLive(TimeValue.of(30, TimeUnit.SECONDS))
                .build();

        PoolingHttpClientConnectionManager pool = PoolingHttpClientConnectionManagerBuilder.create()
                .setMaxConnTotal(props.forwardPoolMaxTotal())
                .setMaxConnPerRoute(props.forwardPoolMaxPerRoute())
                .setDefaultConnectionConfig(connConfig)
                .build();

        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(connect)  // 从池里取连接的等待超时
                .setResponseTimeout(read)
                .build();

        CloseableHttpClient httpClient = HttpClients.custom()
                .setConnectionManager(pool)
                .setDefaultRequestConfig(requestConfig)
                .evictExpiredConnections()
                .evictIdleConnections(TimeValue.of(60, TimeUnit.SECONDS))
                .build();

        HttpComponentsClientHttpRequestFactory factory = new HttpComponentsClientHttpRequestFactory(httpClient);
        return RestClient.builder().requestFactory(factory).build();
    }
}

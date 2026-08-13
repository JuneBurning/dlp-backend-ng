package com.dlp.platform.gateway.forward;

import com.dlp.platform.gateway.config.GatewayProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * RestClientForwarder 生产级行为测试（MockRestServiceServer，无新依赖）：
 * 路径/方法透传、targets 映射寻址、5xx 透传、多值响应头保留、下游持续 5xx 触发熔断返回 503。
 */
class RestClientForwarderTest {

    private MockRestServiceServer server;
    private RestClientForwarder forwarder;

    @BeforeEach
    void setup() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();
        // 小窗口熔断配置：4 次调用、50% 失败率即可打开，便于测试触发
        CircuitBreakerConfig cbConfig = CircuitBreakerConfig.custom()
                .slidingWindowSize(4)
                .minimumNumberOfCalls(4)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .build();
        CircuitBreakerRegistry cbReg = CircuitBreakerRegistry.of(cbConfig);
        RetryRegistry retryReg = RetryRegistry.of(RetryConfig.custom().maxAttempts(1).build());
        forwarder = new RestClientForwarder(restClient, cbReg, retryReg,
                new GatewayProperties(1, 1, Map.of(), 0, 0, 0, 0, null));
    }

    @Test
    void forwardsMethodPathAndResponds() {
        server.expect(requestTo("http://localhost:8085/api/dlp/policies"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("ok", MediaType.TEXT_PLAIN));

        ForwardResponse resp = forwarder.forward(req("dlp-center", 8085, "/api/dlp/policies", "POST"));
        assertThat(resp.status()).isEqualTo(200);
        assertThat(new String(resp.body())).isEqualTo("ok");
        assertThat(resp.headers().get("Content-Type")).contains(MediaType.TEXT_PLAIN_VALUE);
    }

    @Test
    void targetFromMapOverridesLocalhost() {
        forwarder = new RestClientForwarder(
                forwarderRestClient(), CircuitBreakerRegistry.ofDefaults(),
                RetryRegistry.ofDefaults(),
                new GatewayProperties(1, 1, Map.of("dlp-center", "http://override-host:9999"), 0, 0, 0, 0, null));

        server.expect(requestTo("http://override-host:9999/api/dlp/policies"))
                .andRespond(withSuccess("ok", MediaType.TEXT_PLAIN));

        ForwardResponse resp = forwarder.forward(req("dlp-center", 8085, "/api/dlp/policies", "POST"));
        assertThat(resp.status()).isEqualTo(200);
        server.verify();
    }

    @Test
    void serverErrorPassedThroughWithoutThrowing() {
        server.expect(requestTo("http://localhost:8085/api/dlp/policies"))
                .andRespond((req) -> new MockClientHttpResponse("boom".getBytes(), HttpStatus.INTERNAL_SERVER_ERROR));

        ForwardResponse resp = forwarder.forward(req("dlp-center", 8085, "/api/dlp/policies", "POST"));
        assertThat(resp.status()).isEqualTo(500);   // 透传，非 502
        assertThat(new String(resp.body())).isEqualTo("boom");
    }

    @Test
    void multiValueResponseHeaderPreserved() {
        server.expect(requestTo("http://localhost:8085/api/dlp/cookies"))
                .andRespond(req -> {
                    MockClientHttpResponse r = new MockClientHttpResponse("ok".getBytes(), HttpStatus.OK);
                    r.getHeaders().add("Set-Cookie", "session=a");
                    r.getHeaders().add("Set-Cookie", "session=b");
                    return r;
                });

        ForwardResponse resp = forwarder.forward(req("dlp-center", 8085, "/api/dlp/cookies", "GET"));
        List<String> cookies = resp.headers().get("Set-Cookie");
        assertThat(cookies).hasSize(2).contains("session=a", "session=b");
    }

    @Test
    void circuitOpensOnRepeatedServerError() {
        // 4 次 500 → 熔断打开；第 5 次不发起 HTTP，直接返回 503
        for (int i = 0; i < 4; i++) {
            server.expect(requestTo("http://localhost:8085/api/dlp/policies"))
                    .andRespond(req -> new MockClientHttpResponse("boom".getBytes(), HttpStatus.INTERNAL_SERVER_ERROR));
        }
        for (int i = 0; i < 4; i++) {
            ForwardResponse resp = forwarder.forward(req("dlp-center", 8085, "/api/dlp/policies", "POST"));
            assertThat(resp.status()).isEqualTo(500);
        }
        // 熔断打开：不再打下游
        ForwardResponse resp = forwarder.forward(req("dlp-center", 8085, "/api/dlp/policies", "POST"));
        assertThat(resp.status()).isEqualTo(503);
    }

    private RestClient forwarderRestClient() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return builder.build();
    }

    private static ForwardRequest req(String service, int port, String path, String method) {
        return new ForwardRequest(service, port, path, method, Map.of("Content-Type", "application/json"),
                "{}".getBytes());
    }
}

package com.dlp.platform.gateway.forward;

import com.dlp.platform.gateway.config.GatewayProperties;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 生产级 HTTP 转发器。替代原 {@code new RestTemplate()} 实现：
 * <ul>
 *   <li>用注入的 {@link RestClient}（Apache HttpClient5 连接池 + 超时，见 {@code GatewayHttpClientConfig}）。</li>
 *   <li>下游目标 baseURL 取自 {@link GatewayProperties#resolveTarget}，缺省回退 localhost:{port}；
 *       k8s 下由 {@code application-k8s.yml} 映射到 Service DNS 名。</li>
 *   <li>按 serviceName 维度的 Resilience4j 熔断（每实例 JVM 状态）+ 全局重试（仅重试传输错误，不重试 4xx/5xx）。</li>
 *   <li>4xx/5xx 不抛异常，原样透传状态码/响应体/多值头（如多个 Set-Cookie）。</li>
 *   <li>剔除逐跳头（hop-by-hop），透传其余头（含 Authorization）。</li>
 * </ul>
 *
 * <p>熔断语义：下游 5xx 透传给调用方的同时，由 {@link CircuitBreaker#executeSupplier} 记为熔断失败
 * （通过抛 {@link DownstreamErrorException} 携带响应实现：熔断见异常记失败，外层捕获后还原真实响应）；
 * 传输错误（超时/连接拒绝）经重试耗尽后记失败并返回 502；熔断打开时返回 503。
 */
@Component
public class RestClientForwarder implements Forwarder {

    private static final Logger log = LoggerFactory.getLogger(RestClientForwarder.class);

    /** 逐跳头（由 HTTP 客户端自行管理，不从上游透传）。 */
    private static final Set<String> HOP_BY_HOP = Set.of(
            "host", "content-length", "transfer-encoding", "connection",
            "keep-alive", "te", "trailer", "upgrade", "expect");

    private final RestClient restClient;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final RetryRegistry retryRegistry;
    private final GatewayProperties props;

    public RestClientForwarder(RestClient restClient,
                               CircuitBreakerRegistry circuitBreakerRegistry,
                               RetryRegistry retryRegistry,
                               GatewayProperties props) {
        this.restClient = restClient;
        this.circuitBreakerRegistry = circuitBreakerRegistry;
        this.retryRegistry = retryRegistry;
        this.props = props;
    }

    @Override
    public ForwardResponse forward(ForwardRequest req) {
        String base = props.resolveTarget(req.serviceName(), req.port());
        String url = base + req.path();
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("gateway:" + req.serviceName());
        Retry retry = retryRegistry.retry("gateway-forward");

        try {
            return cb.executeSupplier(() -> {
                // 重试仅包裹传输错误（doExchange 在 4xx/5xx 时不抛，故下游业务错误不会被重试）
                ForwardResponse resp = retry.executeSupplier(() -> doExchange(req, url));
                if (resp.status() >= 500) {
                    // 抛出携带响应的异常：熔断记为失败，外层捕获后透传真实响应
                    throw new DownstreamErrorException(resp);
                }
                return resp;
            });
        } catch (DownstreamErrorException e) {
            // 熔断已记失败，这里还原下游真实 5xx 响应给调用方
            return e.response;
        } catch (CallNotPermittedException e) {
            return textResponse(503, "服务暂不可用（熔断中）：" + req.serviceName());
        } catch (Exception e) {
            // 传输错误重试耗尽（熔断已记失败）
            log.warn("转发下游失败：service={}, url={}, err={}", req.serviceName(), url, e.toString());
            return textResponse(502, "下游服务不可达：" + req.serviceName());
        }
    }

    private ForwardResponse doExchange(ForwardRequest req, String url) {
        return restClient.method(HttpMethod.valueOf(req.method()))
                .uri(url)
                .headers(h -> copyRequestHeaders(req, h))
                .body(req.body() == null ? new byte[0] : req.body())
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    byte[] body;
                    try {
                        body = response.getBody().readAllBytes();
                    } catch (IOException e) {
                        body = new byte[0];
                    }
                    Map<String, List<String>> respHeaders = new LinkedHashMap<>();
                    response.getHeaders().forEach(respHeaders::put);
                    return new ForwardResponse(status, body, respHeaders);
                });
    }

    private void copyRequestHeaders(ForwardRequest req, org.springframework.http.HttpHeaders target) {
        if (req.headers() == null) {
            return;
        }
        req.headers().forEach((k, v) -> {
            if (k != null && !HOP_BY_HOP.contains(k.toLowerCase())) {
                target.add(k, v);
            }
        });
    }

    private static ForwardResponse textResponse(int status, String message) {
        return new ForwardResponse(status, message.getBytes(),
                Map.of("Content-Type", List.of("text/plain; charset=UTF-8")));
    }

    /** 携带下游 5xx 响应的内部异常：让熔断记失败，同时不丢失真实响应。 */
    private static final class DownstreamErrorException extends RuntimeException {
        final ForwardResponse response;

        DownstreamErrorException(ForwardResponse response) {
            super("下游返回 " + response.status());
            this.response = response;
        }
    }
}

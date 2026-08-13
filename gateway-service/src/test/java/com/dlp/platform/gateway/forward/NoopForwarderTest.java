package com.dlp.platform.gateway.forward;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link NoopForwarder} 单元测试。兜底转发器返回 503 + 文本（后端服务未配置）。
 */
class NoopForwarderTest {

    private final NoopForwarder forwarder = new NoopForwarder();

    @Test
    void forward_returns503DisabledResponse() {
        ForwardRequest req = new ForwardRequest("dlp-center", 8085, "/api/dlp/policies",
                "GET", Map.of(), new byte[0]);

        ForwardResponse resp = forwarder.forward(req);

        assertThat(resp.status()).isEqualTo(503);
        assertThat(new String(resp.body())).contains("后端服务未配置").contains("dlp-center");
        assertThat(resp.headers().get("Content-Type")).contains("text/plain");
    }

    @Test
    void forward_reflectsRequestedServiceNameInBody() {
        ForwardRequest req = new ForwardRequest("audit-service", 9010, "/x",
                "POST", Map.of(), new byte[0]);

        ForwardResponse resp = forwarder.forward(req);

        assertThat(new String(resp.body())).contains("audit-service");
        assertThat(resp.status()).isEqualTo(503);
    }
}

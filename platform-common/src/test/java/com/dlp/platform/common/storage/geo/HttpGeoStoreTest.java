package com.dlp.platform.common.storage.geo;

import com.dlp.platform.common.storage.GeoStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * {@link HttpGeoStore} 单元测试：HTTP 成功解析 / 空白 IP / HTTP 错误降级 / 坏 JSON 降级。
 * 用 {@link MockRestServiceServer} 拦截 RestTemplate 请求。
 */
class HttpGeoStoreTest {

    private final RestTemplate restTemplate = new RestTemplate();
    private final MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
    private final HttpGeoStore store = new HttpGeoStore(restTemplate, new ObjectMapper(),
            "http://geo.example.com/{ip}");

    @Test
    void successParsesGeoInfo() {
        server.expect(requestTo("http://geo.example.com/10.0.0.1"))
                .andRespond(withSuccess(
                        "{\"country\":\"China\",\"countryCode\":\"CN\",\"city\":\"Hangzhou\",\"asn\":\"AS123\"}",
                        MediaType.APPLICATION_JSON));

        GeoStore.GeoInfo info = store.lookup("t1", "10.0.0.1").orElseThrow();
        assertThat(info.country()).isEqualTo("China");
        assertThat(info.countryCode()).isEqualTo("CN");
        assertThat(info.city()).isEqualTo("Hangzhou");
        assertThat(info.asn()).isEqualTo("AS123");
        server.verify();
    }

    @Test
    void blankIpReturnsEmptyWithoutRequest() {
        // 不应发起 HTTP 请求
        assertThat(store.lookup("t1", null)).isEmpty();
        assertThat(store.lookup("t1", "")).isEmpty();
        assertThat(store.lookup("t1", "  ")).isEmpty();
    }

    @Test
    void httpErrorDegradesToEmpty() {
        server.expect(requestTo("http://geo.example.com/10.0.0.2"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThat(store.lookup("t1", "10.0.0.2")).isEmpty();
        server.verify();
    }

    @Test
    void malformedJsonDegradesToEmpty() {
        server.expect(requestTo("http://geo.example.com/10.0.0.3"))
                .andRespond(withSuccess("not-json", MediaType.TEXT_PLAIN));
        assertThat(store.lookup("t1", "10.0.0.3")).isEmpty();
        server.verify();
    }

    @Test
    void missingFieldsStillReturnsInfoWithNulls() {
        server.expect(requestTo("http://geo.example.com/10.0.0.4"))
                .andRespond(withSuccess("{\"country\":\"China\"}", MediaType.APPLICATION_JSON));
        GeoStore.GeoInfo info = store.lookup("t1", "10.0.0.4").orElseThrow();
        assertThat(info.country()).isEqualTo("China");
        assertThat(info.countryCode()).isNull();
        assertThat(info.city()).isNull();
        server.verify();
    }
}

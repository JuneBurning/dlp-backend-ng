package com.dlp.platform.common.storage.geo;

import com.dlp.platform.common.storage.GeoStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

/**
 * HTTP GeoIP 实现：GET {@code {dlp.geo.http-url-template}}（{ip} 占位）→ JSON
 * {@code {country, countryCode, city, asn}}。仅当 {@code dlp.geo.provider=http} 时启用，
 * 覆盖默认 {@link com.dlp.platform.common.storage.InMemoryGeoStore}。
 * <p>请求/解析失败降级返回 empty（不阻断 ETL 链）。
 */
public class HttpGeoStore implements GeoStore {

    private static final Logger log = LoggerFactory.getLogger(HttpGeoStore.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper mapper;
    private final String urlTemplate;

    public HttpGeoStore(RestTemplate restTemplate, ObjectMapper mapper, String urlTemplate) {
        this.restTemplate = restTemplate;
        this.mapper = mapper;
        this.urlTemplate = urlTemplate;
        log.info("HTTP GeoIP 富化就绪 template={}", urlTemplate);
    }

    @Override
    public Optional<GeoInfo> lookup(String tenantId, String ip) {
        if (ip == null || ip.isBlank()) {
            return Optional.empty();
        }
        String url = urlTemplate.replace("{ip}", ip);
        try {
            String resp = restTemplate.getForObject(url, String.class);
            if (resp == null || resp.isBlank()) {
                return Optional.empty();
            }
            JsonNode node = mapper.readTree(resp);
            return Optional.of(new GeoInfo(
                    text(node, "country"),
                    text(node, "countryCode"),
                    text(node, "city"),
                    text(node, "asn")
            ));
        } catch (Exception e) {
            log.warn("HTTP GeoIP 查询失败 ip={}: {}", ip, e.getMessage());
            return Optional.empty();
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode n = node.get(field);
        return (n == null || n.isNull()) ? null : n.asText();
    }
}

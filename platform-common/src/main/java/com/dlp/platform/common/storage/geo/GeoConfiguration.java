package com.dlp.platform.common.storage.geo;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import com.dlp.platform.common.storage.GeoStore;
import com.dlp.platform.common.storage.InMemoryGeoStore;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * GeoIP 富化装配。
 * <p>{@code dlp.geo.provider=inmem}（缺省）：{@link InMemoryGeoStore} 兜底；
 * {@code dlp.geo.provider=http}：{@link HttpGeoStore} 覆盖，调用外部 GeoIP 端点。
 * <p>注意：内存兜底也在此显式注册（带 {@code @ConditionalOnMissingBean}），避免依赖
 * {@code PlatformCommonAutoConfiguration} 的注册顺序。
 */
@Configuration
@EnableConfigurationProperties(GeoProperties.class)
public class GeoConfiguration {

    @Bean
    @ConditionalOnMissingBean(GeoStore.class)
    @ConditionalOnProperty(prefix = "dlp.geo", name = "provider", havingValue = "inmem", matchIfMissing = true)
    public GeoStore inMemoryGeoStore() {
        return new InMemoryGeoStore();
    }

    @Bean
    @ConditionalOnMissingBean(GeoStore.class)
    @ConditionalOnProperty(prefix = "dlp.geo", name = "provider", havingValue = "http")
    public GeoStore httpGeoStore(GeoProperties props, ObjectMapper mapper) {
        RestTemplate restTemplate = new RestTemplate();
        return new HttpGeoStore(restTemplate, mapper, props.getHttpUrlTemplate());
    }
}

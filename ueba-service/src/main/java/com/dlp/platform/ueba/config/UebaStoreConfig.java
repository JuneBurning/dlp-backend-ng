package com.dlp.platform.ueba.config;

import com.dlp.platform.common.storage.nebula.NebulaGraphProperties;
import com.dlp.platform.ueba.repository.EntityStore;
import com.dlp.platform.ueba.repository.NebulaEntityStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vesoft.nebula.client.graph.SessionPool;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * UEBA 实体存储装配：接入 NebulaGraph 顶点（{@link NebulaEntityStore}）。
 * SessionPool 由 platform-common 的 NebulaGraphConfiguration 在
 * {@code dlp.graph.provider=nebula} 时提供。
 */
@Configuration
public class UebaStoreConfig {

    @Bean
    @ConditionalOnMissingBean(EntityStore.class)
    public EntityStore entityStore(SessionPool sessionPool, ObjectMapper objectMapper,
                                   NebulaGraphProperties props) {
        return new NebulaEntityStore(sessionPool, objectMapper, props.isAutoInitSchema());
    }
}

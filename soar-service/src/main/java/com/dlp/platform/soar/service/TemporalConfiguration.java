package com.dlp.platform.soar.service;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Temporal 客户端接入配置。仅当 {@code dlp.soar.engine.provider=temporal} 时启用，
 * 提供 {@link WorkflowClient} Bean 供 {@link TemporalWorkflowEngine} 与 {@link TemporalWorkerStarter} 使用。
 */
@Configuration
@ConditionalOnProperty(prefix = "dlp.soar.engine", name = "provider", havingValue = "temporal")
public class TemporalConfiguration {

    private static final Logger log = LoggerFactory.getLogger(TemporalConfiguration.class);

    @Bean(destroyMethod = "shutdown")
    public WorkflowServiceStubs workflowServiceStubs(
            @Value("${dlp.soar.temporal.target:127.0.0.1:7233}") String target) {
        WorkflowServiceStubs stubs = WorkflowServiceStubs.newInstance(
                WorkflowServiceStubsOptions.newBuilder().setTarget(target).build());
        log.info("Temporal 服务端连接就绪 target={}", target);
        return stubs;
    }

    @Bean
    public WorkflowClient workflowClient(WorkflowServiceStubs stubs,
                                         @Value("${dlp.soar.temporal.namespace:default}") String namespace) {
        return WorkflowClient.newInstance(stubs,
                WorkflowClientOptions.newBuilder().setNamespace(namespace).build());
    }
}

package com.dlp.platform.common.config;

import com.dlp.platform.common.api.GlobalExceptionHandler;
import com.dlp.platform.common.auth.AesGcmEncryptor;
import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.common.auth.TotpService;
import com.dlp.platform.common.context.TenantContextFilter;
import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.storage.AlertStore;
import com.dlp.platform.common.retention.MigrationJobStore;
import com.dlp.platform.common.retention.RetentionService;
import com.dlp.platform.common.storage.RetentionStore;
import com.dlp.platform.common.storage.DlqStore;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.common.storage.InMemoryAlertStore;
import com.dlp.platform.common.storage.InMemoryDlqStore;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryGraphStore;
import com.dlp.platform.common.storage.InMemoryTimeSeriesStore;
import com.dlp.platform.common.storage.InMemoryVectorStore;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.storage.VectorStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.InMemoryTenantRegistry;
import com.dlp.platform.common.tenant.SecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.common.tenant.TenantRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 平台共享内核自动配置。
 * 注册横切能力：事件总线（EventBus/Kafka 抽象）、事件存储（EventSink/EventSearchStore，ES 抽象）、
 * 告警存储（AlertStore）、死信队列（DlqStore）、规则匹配器、租户守卫、安全审计告警器，
 * 以及 Web 层的租户上下文过滤器和全局异常处理器。
 * 所有默认实现以 @ConditionalOnMissingBean 注册，允许真实中间件实现覆盖。
 */
@AutoConfiguration
@EnableConfigurationProperties(AuthProperties.class)
public class PlatformCommonAutoConfiguration {

    // --- 中间件抽象的默认内存实现 ---

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "dlp.bus", name = "provider", havingValue = "inmem", matchIfMissing = true)
    public EventBus eventBus() {
        return new InMemoryEventBus();
    }

    /**
     * 单个 InMemoryEventStore 实例同时满足 EventSink（写入）与 EventSearchStore（检索）注入。
     */
    @Bean
    @ConditionalOnMissingBean
    public InMemoryEventStore inMemoryEventStore() {
        return new InMemoryEventStore();
    }

    @Bean
    @ConditionalOnMissingBean
    public AlertStore alertStore() {
        return new InMemoryAlertStore();
    }

    @Bean
    @ConditionalOnMissingBean
    public DlqStore dlqStore() {
        return new InMemoryDlqStore();
    }

    @Bean
    @ConditionalOnMissingBean
    public ObjectStore objectStore(com.dlp.platform.common.crypto.EncryptionService encryption) {
        return new com.dlp.platform.common.crypto.EncryptingObjectStore(encryption);
    }

    @Bean
    @ConditionalOnMissingBean
    public GraphStore graphStore() {
        return new InMemoryGraphStore();
    }

    @Bean
    @ConditionalOnMissingBean
    public TimeSeriesStore timeSeriesStore() {
        return new InMemoryTimeSeriesStore();
    }

    /** 资产富化存储（默认内存兜底；dlp.asset.provider=opensearch 时被 OpenSearchAssetStore 覆盖）。 */
    @Bean
    @ConditionalOnMissingBean
    public com.dlp.platform.common.storage.AssetStore assetStore() {
        return new com.dlp.platform.common.storage.InMemoryAssetStore();
    }

    @Bean
    @ConditionalOnMissingBean
    public com.dlp.platform.common.crypto.KmsClient kmsClient() {
        return new com.dlp.platform.common.crypto.InMemoryKmsClient();
    }

    @Bean
    @ConditionalOnMissingBean
    public com.dlp.platform.common.crypto.EncryptionService encryptionService(
            com.dlp.platform.common.crypto.KmsClient kms) {
        return new com.dlp.platform.common.crypto.InMemoryEncryptionService(kms);
    }

    @Bean
    @ConditionalOnMissingBean
    public com.dlp.platform.common.security.TlsPolicyChecker tlsPolicyChecker(@Value("${dlp.tls.min-version:TLSv1.2}") String minVersion) {
        return new com.dlp.platform.common.security.TlsPolicyChecker(minVersion);
    }

    @Bean
    @ConditionalOnMissingBean
    public com.dlp.platform.common.resilience.CheckpointStore checkpointStore() {
        return new com.dlp.platform.common.resilience.InMemoryCheckpointStore();
    }

    @Bean
    @ConditionalOnMissingBean
    public com.dlp.platform.common.resilience.HealthChecker healthChecker() {
        return new com.dlp.platform.common.resilience.InMemoryHealthChecker();
    }

    @Bean
    @ConditionalOnMissingBean
    public com.dlp.platform.common.resilience.ServiceRegistry serviceRegistry() {
        return new com.dlp.platform.common.resilience.ServiceRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public com.dlp.platform.common.resilience.HealthCheckScheduler healthCheckScheduler(
            com.dlp.platform.common.resilience.HealthChecker healthChecker,
            com.dlp.platform.common.resilience.ServiceRegistry registry) {
        return new com.dlp.platform.common.resilience.HealthCheckScheduler(healthChecker, registry);
    }

    @Bean
    @ConditionalOnMissingBean
    public RetentionService retentionService(RetentionStore store) {
        return new RetentionService(store);
    }

    @Bean
    @ConditionalOnMissingBean
    public MigrationJobStore migrationJobStore() {
        return new MigrationJobStore();
    }

    @Bean
    @ConditionalOnMissingBean
    public com.dlp.platform.common.retention.MigrationRetryProcessor migrationRetryProcessor(
            MigrationJobStore jobStore, SecurityAuditAlerter alerter) {
        return new com.dlp.platform.common.retention.MigrationRetryProcessor(jobStore, alerter, 0);
    }

    @Bean
    @ConditionalOnMissingBean
    public VectorStore vectorStore() {
        return new InMemoryVectorStore();
    }

    @Bean
    @ConditionalOnMissingBean
    public PolicyRuleMatcher policyRuleMatcher(ObjectMapper objectMapper) {
        return new PolicyRuleMatcher(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public SecurityAuditAlerter securityAuditAlerter() {
        return new InMemorySecurityAuditAlerter();
    }

    @Bean
    @ConditionalOnMissingBean
    public TenantRegistry tenantRegistry() {
        return new InMemoryTenantRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public TenantGuard tenantGuard(SecurityAuditAlerter alerter) {
        return new TenantGuard(alerter);
    }

    /**
     * 共享 JWT 服务（HS256，无外部依赖）。platform-service 用于签发，gateway-service 用于校验，
     * 两端绑定同一 dlp.auth.jwt-secret → 同一 JWT 互通。仅当配置了 dlp.auth.jwt-secret 时注册
     *（dlp-center 不校验 JWT、不设该属性，故不注册，避免空 bean）。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "dlp.auth", name = "jwt-secret")
    public JwtTokenService jwtTokenService(AuthProperties props, ObjectMapper objectMapper) {
        return new JwtTokenService(props, objectMapper);
    }

    /**
     * TOTP 服务（RFC 6238 自实现，无外部 TOTP 库）。仅 auth 服务（设置 dlp.auth.jwt-secret）实例化。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "dlp.auth", name = "jwt-secret")
    public TotpService totpService() {
        return new TotpService();
    }

    /**
     * AES-256-GCM 加密器（TOTP 密钥/恢复码落库加密）。密钥来自 dlp.auth.mfa.secret-encrypt-key。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "dlp.auth", name = "jwt-secret")
    public AesGcmEncryptor aesGcmEncryptor(AuthProperties props) {
        String key = props.mfa() != null ? props.mfa().secretEncryptKey() : null;
        return new AesGcmEncryptor(key);
    }

    // --- Web 层横切 ---

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public TenantContextFilter tenantContextFilter(ObjectMapper objectMapper) {
        return new TenantContextFilter(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }
}

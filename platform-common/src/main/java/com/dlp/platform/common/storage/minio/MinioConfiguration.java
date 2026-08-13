package com.dlp.platform.common.storage.minio;

import com.dlp.platform.common.crypto.EncryptingObjectStore;
import com.dlp.platform.common.crypto.EncryptionService;
import com.dlp.platform.common.storage.ObjectStore;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MinIO 接入配置。仅当 {@code dlp.object.provider=minio} 时启用，
 * 覆盖 platform-common 默认的内存 ObjectStore。
 *
 * <p>仍以 {@link EncryptingObjectStore} 包装（静态加密 Req 17.3），
 * 但密文落地到 MinIO 而非内存。
 */
@Configuration
@EnableConfigurationProperties(MinioProperties.class)
@ConditionalOnProperty(prefix = "dlp.object", name = "provider", havingValue = "minio")
public class MinioConfiguration {

    private static final Logger log = LoggerFactory.getLogger(MinioConfiguration.class);

    @Bean
    @ConditionalOnMissingBean(MinioClient.class)
    public MinioClient minioClient(MinioProperties props) {
        MinioClient client = MinioClient.builder()
                .endpoint(props.getEndpoint())
                .credentials(props.getAccessKey(), props.getSecretKey())
                .build();
        if (props.isAutoCreateBucket()) {
            ensureBucket(client, props.getBucket());
        }
        log.info("MinIO 客户端就绪 endpoint={} bucket={}", props.getEndpoint(), props.getBucket());
        return client;
    }

    @Bean
    @ConditionalOnMissingBean(ObjectStore.class)
    public ObjectStore minioObjectStore(MinioClient client, MinioProperties props, EncryptionService encryption) {
        MinioObjectStore delegate = new MinioObjectStore(client, props.getBucket());
        return new EncryptingObjectStore(encryption, delegate);
    }

    private void ensureBucket(MinioClient client, String bucket) {
        try {
            boolean exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
            if (!exists) {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                log.info("MinIO 桶已创建 bucket={}", bucket);
            }
        } catch (Exception e) {
            throw new MinioStoreException("初始化 MinIO 桶失败: " + bucket, e);
        }
    }
}

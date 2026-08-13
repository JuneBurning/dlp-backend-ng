package com.dlp.platform.common.storage.minio;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MinIO 连接配置。通过 dlp.object.minio.* 配置；
 * dlp.object.provider=minio 时启用 {@link MinioObjectStore}。
 */
@ConfigurationProperties(prefix = "dlp.object.minio")
public class MinioProperties {

    /** S3 endpoint，如 http://127.0.0.1:9100。 */
    private String endpoint = "http://127.0.0.1:9000";

    /** access key。 */
    private String accessKey = "minioadmin";

    /** secret key。 */
    private String secretKey = "minioadmin";

    /** 存放对象的桶名。 */
    private String bucket = "dlp-objects";

    /** 是否在启动时自动创建桶。 */
    private boolean autoCreateBucket = true;

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getAccessKey() {
        return accessKey;
    }

    public void setAccessKey(String accessKey) {
        this.accessKey = accessKey;
    }

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public String getBucket() {
        return bucket;
    }

    public void setBucket(String bucket) {
        this.bucket = bucket;
    }

    public boolean isAutoCreateBucket() {
        return autoCreateBucket;
    }

    public void setAutoCreateBucket(boolean autoCreateBucket) {
        this.autoCreateBucket = autoCreateBucket;
    }
}

package com.dlp.platform.common.storage.minio;

import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.storage.TenantIdValidator;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * MinIO 实现的对象存储（替代 InMemoryObjectStore，对应 design.md：MinIO S3 兼容对象存储，证据/附件）。
 *
 * <p>对象名 = {@code tenantId/key}（租户前缀隔离，Req 13.4 对象存储前缀）；
 * objectRef = {@code bucket/tenantId/key}。所有读写按 objectRef 定位。
 */
public class MinioObjectStore implements ObjectStore {

    private static final Logger log = LoggerFactory.getLogger(MinioObjectStore.class);

    private final MinioClient client;
    private final String bucket;

    public MinioObjectStore(MinioClient client, String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    @Override
    public String put(String tenantId, String key, byte[] content) {
        TenantIdValidator.requireNonBlank(tenantId);
        String objectName = tenantId + "/" + key;
        try (InputStream in = new ByteArrayInputStream(content)) {
            client.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectName)
                    .stream(in, content.length, -1)
                    .build());
            log.debug("MinIO 写入对象 bucket={} object={}", bucket, objectName);
            return bucket + "/" + objectName;
        } catch (Exception e) {
            throw new MinioStoreException("写入对象失败: " + objectName, e);
        }
    }

    @Override
    public boolean exists(String objectRef) {
        String objectName = objectName(objectRef);
        try {
            client.statObject(StatObjectArgs.builder().bucket(bucket).object(objectName).build());
            return true;
        } catch (ErrorResponseException e) {
            return false;
        } catch (Exception e) {
            throw new MinioStoreException("查询对象存在性失败: " + objectRef, e);
        }
    }

    @Override
    public byte[] get(String objectRef) {
        String objectName = objectName(objectRef);
        try (InputStream in = client.getObject(GetObjectArgs.builder()
                .bucket(bucket).object(objectName).build())) {
            return in.readAllBytes();
        } catch (ErrorResponseException e) {
            return null;
        } catch (Exception e) {
            throw new MinioStoreException("读取对象失败: " + objectRef, e);
        }
    }

    @Override
    public boolean delete(String objectRef) {
        String objectName = objectName(objectRef);
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(objectName).build());
            return true;
        } catch (Exception e) {
            throw new MinioStoreException("删除对象失败: " + objectRef, e);
        }
    }

    /** 从 objectRef（bucket/tenantId/key）还原 objectName（tenantId/key）。 */
    private String objectName(String objectRef) {
        String prefix = bucket + "/";
        return objectRef.startsWith(prefix) ? objectRef.substring(prefix.length()) : objectRef;
    }
}

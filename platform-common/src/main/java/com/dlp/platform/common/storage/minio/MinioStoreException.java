package com.dlp.platform.common.storage.minio;

/** MinIO 对象存储操作异常。 */
public class MinioStoreException extends RuntimeException {

    public MinioStoreException(String message) {
        super(message);
    }

    public MinioStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}

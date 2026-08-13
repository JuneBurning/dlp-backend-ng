package com.dlp.platform.common.storage.opensearch;

/** OpenSearch 存储操作异常（连接、索引、检索失败等）。 */
public class OpenSearchStoreException extends RuntimeException {

    public OpenSearchStoreException(String message) {
        super(message);
    }

    public OpenSearchStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}

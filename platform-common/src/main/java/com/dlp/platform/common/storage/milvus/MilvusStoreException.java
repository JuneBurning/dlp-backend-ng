package com.dlp.platform.common.storage.milvus;

/** Milvus 向量存储操作异常。 */
public class MilvusStoreException extends RuntimeException {

    public MilvusStoreException(String message) {
        super(message);
    }

    public MilvusStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}

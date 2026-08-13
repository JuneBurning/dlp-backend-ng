package com.dlp.platform.common.storage.clickhouse;

/** ClickHouse 时序存储操作异常。 */
public class ClickHouseStoreException extends RuntimeException {

    public ClickHouseStoreException(String message) {
        super(message);
    }

    public ClickHouseStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}

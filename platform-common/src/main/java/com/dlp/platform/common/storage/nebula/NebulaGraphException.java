package com.dlp.platform.common.storage.nebula;

/** NebulaGraph 操作异常（连接、nGQL 执行、schema 初始化失败等）。 */
public class NebulaGraphException extends RuntimeException {

    public NebulaGraphException(String message) {
        super(message);
    }

    public NebulaGraphException(String message, Throwable cause) {
        super(message, cause);
    }
}

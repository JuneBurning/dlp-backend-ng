package com.dlp.platform.common.storage.kafka;

/** Kafka 事件总线操作异常（发布/反序列化失败等）。 */
public class KafkaBusException extends RuntimeException {

    public KafkaBusException(String message) {
        super(message);
    }

    public KafkaBusException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.dlp.platform.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * 统一错误响应。序列化为 JSON 返回给调用方。
 * 字段：code（机器可读错误码）、message、timestamp、traceId、details、retryAfterSeconds。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponse {

    private final String code;
    private final String message;
    private final Instant timestamp;
    private final String traceId;
    private final List<String> details;
    private final Long retryAfterSeconds;

    public ErrorResponse(String code, String message, Instant timestamp, String traceId,
                         List<String> details, Long retryAfterSeconds) {
        this.code = code;
        this.message = message;
        this.timestamp = timestamp;
        this.traceId = traceId;
        this.details = details;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public static ErrorResponse of(ErrorCode errorCode, String message, String traceId) {
        return new ErrorResponse(errorCode.getCode(), message, Instant.now(), traceId, null, null);
    }

    public static ErrorResponse of(ErrorCode errorCode, String message, String traceId, List<String> details) {
        return new ErrorResponse(errorCode.getCode(), message, Instant.now(), traceId, details, null);
    }

    public static ErrorResponse rateLimited(String message, String traceId, long retryAfterSeconds) {
        return new ErrorResponse(ErrorCode.RATE_LIMITED.getCode(), message, Instant.now(), traceId,
                null, retryAfterSeconds);
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public String getTraceId() {
        return traceId;
    }

    public List<String> getDetails() {
        return details;
    }

    public Long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}

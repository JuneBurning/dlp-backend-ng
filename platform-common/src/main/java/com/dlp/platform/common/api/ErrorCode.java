package com.dlp.platform.common.api;

import org.springframework.http.HttpStatus;

/**
 * 统一错误码。每个错误码绑定一个 HTTP 状态码与机器可读 code 字符串。
 * 用于 ErrorResponse 序列化，便于前端与跨服务一致性处理。
 */
public enum ErrorCode {

    // --- 校验类（400） ---
    VALIDATION_FAILED("VALIDATION_FAILED", HttpStatus.BAD_REQUEST, "参数校验失败"),
    INVALID_PARAMETER("INVALID_PARAMETER", HttpStatus.BAD_REQUEST, "非法参数"),
    MISSING_PARAMETER("MISSING_PARAMETER", HttpStatus.BAD_REQUEST, "缺失必填参数"),
    PARAMETER_OUT_OF_RANGE("PARAMETER_OUT_OF_RANGE", HttpStatus.BAD_REQUEST, "参数超出允许范围"),
    INVALID_TIME_RANGE("INVALID_TIME_RANGE", HttpStatus.BAD_REQUEST, "时间范围非法"),

    // --- 租户上下文类（400/403） ---
    TENANT_CONTEXT_MISSING("TENANT_CONTEXT_MISSING", HttpStatus.BAD_REQUEST, "租户上下文缺失或非法"),
    TENANT_ID_MISSING("TENANT_ID_MISSING", HttpStatus.BAD_REQUEST, "数据实体缺失 tenantId"),
    CROSS_TENANT_ACCESS_DENIED("CROSS_TENANT_ACCESS_DENIED", HttpStatus.FORBIDDEN, "越权访问被拒绝"),

    // --- 鉴权/限流类 ---
    AUTH_FAILED("AUTH_FAILED", HttpStatus.UNAUTHORIZED, "鉴权失败"),
    UNAUTHORIZED("UNAUTHORIZED", HttpStatus.UNAUTHORIZED, "未授权"),
    PERMISSION_DENIED("PERMISSION_DENIED", HttpStatus.FORBIDDEN, "权限不足"),
    RATE_LIMITED("RATE_LIMITED", HttpStatus.TOO_MANY_REQUESTS, "请求被限流"),

    // --- 资源不存在类（404） ---
    NOT_FOUND("NOT_FOUND", HttpStatus.NOT_FOUND, "资源不存在"),

    // --- 业务规则类（409/422） ---
    BUSINESS_RULE_VIOLATED("BUSINESS_RULE_VIOLATED", HttpStatus.UNPROCESSABLE_ENTITY, "违反业务规则"),
    BATCH_SIZE_EXCEEDED("BATCH_SIZE_EXCEEDED", HttpStatus.UNPROCESSABLE_ENTITY, "批量数量超出上限"),
    BATCH_OVERSIZE("BATCH_OVERSIZE", HttpStatus.UNPROCESSABLE_ENTITY, "批次超限"),
    DUPLICATE("DUPLICATE", HttpStatus.CONFLICT, "资源重复"),
    STATE_TRANSITION_ILLEGAL("STATE_TRANSITION_ILLEGAL", HttpStatus.CONFLICT, "状态转换非法"),

    // --- 安全传输/加密/容错类（500/503） ---
    TRANSPORT_SECURITY("TRANSPORT_SECURITY", HttpStatus.BAD_REQUEST, "传输安全校验失败"),
    STORAGE_UNAVAILABLE("STORAGE_UNAVAILABLE", HttpStatus.SERVICE_UNAVAILABLE, "存储不可用"),
    ENCRYPTION_FAILED("ENCRYPTION_FAILED", HttpStatus.INTERNAL_SERVER_ERROR, "加密失败"),
    KMS_UNAVAILABLE("KMS_UNAVAILABLE", HttpStatus.SERVICE_UNAVAILABLE, "密钥管理服务不可用"),
    INTERNAL_ERROR("INTERNAL_ERROR", HttpStatus.INTERNAL_SERVER_ERROR, "内部错误");

    private final String code;
    private final HttpStatus httpStatus;
    private final String message;

    ErrorCode(String code, HttpStatus httpStatus, String message) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getMessage() {
        return message;
    }

    public int statusCode() {
        return httpStatus.value();
    }
}

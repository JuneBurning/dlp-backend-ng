package com.dlp.platform.common.exception;

import com.dlp.platform.common.api.ErrorCode;

/**
 * 平台异常基类。所有业务/校验异常继承此类，携带统一 ErrorCode。
 * 由 GlobalExceptionHandler 统一转换为 ErrorResponse。
 */
public class PlatformException extends RuntimeException {

    private final ErrorCode errorCode;

    public PlatformException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public PlatformException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}

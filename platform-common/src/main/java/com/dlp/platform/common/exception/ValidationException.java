package com.dlp.platform.common.exception;

import com.dlp.platform.common.api.ErrorCode;

/** 参数/业务校验失败（400）。 */
public class ValidationException extends PlatformException {

    public ValidationException(String message) {
        super(ErrorCode.VALIDATION_FAILED, message);
    }

    public ValidationException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}

package com.dlp.platform.common.exception;

import com.dlp.platform.common.api.ErrorCode;

/** 鉴权失败（401，Req 1.4）。 */
public class AuthException extends PlatformException {

    public AuthException(String message) {
        super(ErrorCode.AUTH_FAILED, message);
    }
}

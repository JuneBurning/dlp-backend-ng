package com.dlp.platform.common.exception;

import com.dlp.platform.common.api.ErrorCode;

/** 资源不存在（404）。 */
public class NotFoundException extends PlatformException {

    public NotFoundException(String message) {
        super(ErrorCode.NOT_FOUND, message);
    }
}

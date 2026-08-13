package com.dlp.platform.common.exception;

import com.dlp.platform.common.api.ErrorCode;

/** 违反业务规则（422）。 */
public class BusinessRuleException extends PlatformException {

    public BusinessRuleException(String message) {
        super(ErrorCode.BUSINESS_RULE_VIOLATED, message);
    }

    public BusinessRuleException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}

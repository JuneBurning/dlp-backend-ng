package com.dlp.platform.common.exception;

import com.dlp.platform.common.api.ErrorCode;

/** 请求被限流（429，Req 1.8）。携带建议重试等待时长（秒）。 */
public class RateLimitException extends PlatformException {

    private final long retryAfterSeconds;

    public RateLimitException(long retryAfterSeconds) {
        super(ErrorCode.RATE_LIMITED, "请求被限流，建议 " + retryAfterSeconds + " 秒后重试");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}

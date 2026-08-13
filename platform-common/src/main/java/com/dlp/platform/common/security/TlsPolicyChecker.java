package com.dlp.platform.common.security;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.BusinessRuleException;

/**
 * TLS 策略校验器（Req 17.1/17.2）。强制协商 TLS 版本 ≥ 最低版本（默认 TLSv1.2）；
 * 低于最低版本或握手失败（null/非法）拒绝连接并返回传输安全校验失败错误。
 */
public class TlsPolicyChecker {

    private final String minVersion;

    public TlsPolicyChecker(String minVersion) {
        this.minVersion = minVersion == null ? "TLSv1.2" : minVersion;
    }

    /** 协商版本是否合规。null/blank（握手失败）或低于最低版本返回 false。 */
    public boolean isCompliant(String negotiatedVersion) {
        if (negotiatedVersion == null || negotiatedVersion.isBlank()) {
            return false; // 握手失败
        }
        return rank(negotiatedVersion) >= rank(minVersion);
    }

    /** 校验；不合规抛传输安全错误。 */
    public void requireTls(String negotiatedVersion) {
        if (!isCompliant(negotiatedVersion)) {
            throw new BusinessRuleException(ErrorCode.TRANSPORT_SECURITY,
                    "TLS 协商版本低于最低要求或握手失败：negotiated=" + negotiatedVersion + " min=" + minVersion);
        }
    }

    /** TLS 版本排序：TLSv1.0=1, TLSv1.1=2, TLSv1.2=3, TLSv1.3=4，未知=0。 */
    private static int rank(String version) {
        if (version == null) {
            return 0;
        }
        if (version.contains("1.3")) {
            return 4;
        }
        if (version.contains("1.2")) {
            return 3;
        }
        if (version.contains("1.1")) {
            return 2;
        }
        if (version.contains("1.0")) {
            return 1;
        }
        return 0;
    }
}

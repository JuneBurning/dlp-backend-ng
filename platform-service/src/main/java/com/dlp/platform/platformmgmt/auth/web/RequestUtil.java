package com.dlp.platform.platformmgmt.auth.web;

import jakarta.servlet.http.HttpServletRequest;

/** 请求工具：客户端 IP、User-Agent。 */
public final class RequestUtil {

    private RequestUtil() {
    }

    public static String clientIp(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            int c = xff.indexOf(',');
            return (c < 0 ? xff : xff.substring(0, c)).trim();
        }
        String real = req.getHeader("X-Real-IP");
        if (real != null && !real.isBlank()) {
            return real.trim();
        }
        return req.getRemoteAddr();
    }

    public static String userAgent(HttpServletRequest req) {
        return req.getHeader("User-Agent");
    }
}

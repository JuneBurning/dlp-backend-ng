package com.dlp.platform.gateway.forward;

import java.util.Map;

/** 转发请求（网关→后端服务域）。 */
public record ForwardRequest(
        String serviceName,
        int port,
        String path,
        String method,
        Map<String, String> headers,
        byte[] body
) {
}

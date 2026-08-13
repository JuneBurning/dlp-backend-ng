package com.dlp.platform.gateway.forward;

import java.util.List;
import java.util.Map;

/**
 * 后端响应。headers 为多值结构（如多个 Set-Cookie），避免压成首值丢失。
 */
public record ForwardResponse(int status, byte[] body, Map<String, List<String>> headers) {
}

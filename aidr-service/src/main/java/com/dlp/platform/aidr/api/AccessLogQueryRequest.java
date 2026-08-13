package com.dlp.platform.aidr.api;

import java.time.Instant;

/** AI 访问日志查询请求（Req 10.3/10.4）。 */
public record AccessLogQueryRequest(String appId, Instant from, Instant to, Integer page, Integer size) {
}

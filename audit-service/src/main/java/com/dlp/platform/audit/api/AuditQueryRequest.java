package com.dlp.platform.audit.api;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/**
 * 审计查询请求（Req 3.1/3.2）。channel 须为六大审计通道之一；时间范围起始≤结束；
 * page 从 1 开始、size 1-100（默认 20）。
 */
public record AuditQueryRequest(
        @NotBlank(message = "channel 不能为空") String channel,
        Instant from,
        Instant to,
        String text,
        Integer page,
        Integer size
) {
}

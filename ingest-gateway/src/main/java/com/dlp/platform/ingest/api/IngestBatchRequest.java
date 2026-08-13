package com.dlp.platform.ingest.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * 摄取批次请求体（Req 1.1/1.2）。
 * channel ∈ 六大通道+cloud+ai；events 数量 1-10000；批次序列化体积 ≤10MB（服务层校验）。
 */
public record IngestBatchRequest(
        @NotBlank(message = "channel 不能为空") String channel,
        @NotNull(message = "events 不能为空")
        @Size(min = 1, max = 10000, message = "事件数量必须在 1-10000 之间")
        List<@NotNull(message = "事件不能为空") Map<String, Object>> events
) {
}

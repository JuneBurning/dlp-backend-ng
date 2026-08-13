package com.dlp.platform.dlp.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 批量处置请求（Req 4.6/4.7）。eventIds ≤500。 */
public record BatchHandleRequest(
        @NotEmpty(message = "eventIds 不能为空")
        @Size(max = 500, message = "批量事件标识不能超过 500 个")
        List<String> eventIds,
        @NotBlank(message = "action 不能为空") String action
) {
}

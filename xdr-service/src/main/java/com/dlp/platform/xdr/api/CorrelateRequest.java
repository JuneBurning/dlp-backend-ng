package com.dlp.platform.xdr.api;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** 告警关联请求（Req 5.3/5.4）：alertIds 数量 2-500 且均存在。 */
public record CorrelateRequest(@NotNull @NotEmpty(message = "alertIds 不能为空") List<String> alertIds) {
}

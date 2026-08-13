package com.dlp.platform.dlp.api;

/** DLP 事件查询请求（Req 4.1/4.2）。字段均可空=不限；page 从 1、size 1-100 默认 20。 */
public record EventQueryRequest(
        String severity,
        String status,
        String ruleId,
        String text,
        Integer page,
        Integer size
) {
}

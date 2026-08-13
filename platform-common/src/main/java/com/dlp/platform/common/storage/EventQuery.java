package com.dlp.platform.common.storage;

import com.dlp.platform.common.enums.Channel;

import java.time.Instant;

/**
 * 事件检索查询条件（EventSearchStore 用）。
 */
public record EventQuery(
        Channel channel,      // 可空=不限通道
        Instant from,         // 起始时间（含），可空
        Instant to,           // 结束时间（含），可空
        String text           // 全文关键词（在 payload/labels 中匹配），可空
) {
}

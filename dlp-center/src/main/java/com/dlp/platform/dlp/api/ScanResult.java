package com.dlp.platform.dlp.api;

/** 敏感数据扫描结果（Req 4.11）：扫描状态与命中的敏感数据条目数量。 */
public record ScanResult(String status, int hitCount) {
}

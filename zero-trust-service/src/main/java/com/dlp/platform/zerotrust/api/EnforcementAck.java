package com.dlp.platform.zerotrust.api;

/** 策略执行确认（Req 7.3/7.4）：成功或失败（含原因）。 */
public record EnforcementAck(String sessionId, boolean success, String reason) {
}

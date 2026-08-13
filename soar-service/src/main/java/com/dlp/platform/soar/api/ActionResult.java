package com.dlp.platform.soar.api;

/** 动作执行结果（Req 8.3）。 */
public record ActionResult(String actionId, boolean success, String reason) {
}

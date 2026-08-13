package com.dlp.platform.audit.api;

/** 屏幕审计事件录屏引用（指向对象存储，Req 3.3）。 */
public record ScreenRecordingRef(String objectRef, String eventId) {
}

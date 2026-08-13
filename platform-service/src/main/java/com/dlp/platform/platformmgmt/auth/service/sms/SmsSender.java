package com.dlp.platform.platformmgmt.auth.service.sms;

/** 短信下发器（gated + 内存兜底）。默认 {@link LogSmsSender}，provider=aliyun 时 {@link AliyunSmsSender}。 */
public interface SmsSender {

    /** 下发验证码。返回值仅在 provider=log 时为 code 本身（便于 dev 响应回传），aliyun 返回 null。 */
    String send(String phoneNumber, String code);

    String provider();
}

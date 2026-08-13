package com.dlp.platform.platformmgmt.auth.service.sms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 默认短信下发器：仅日志输出（dev/无阿里云凭证时）。返回 code 本身供控制器在 dev 响应里回传（dlp.auth.sms.provider=log）。
 * 由 {@link SmsConfiguration} 注册为 @Bean。
 */
public class LogSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(LogSmsSender.class);

    @Override
    public String send(String phoneNumber, String code) {
        log.warn("[SMS-LOG] 发送验证码到 {}：code={}（provider=log，仅日志；生产请改 provider=aliyun）", phoneNumber, code);
        return code;
    }

    @Override
    public String provider() {
        return "log";
    }
}

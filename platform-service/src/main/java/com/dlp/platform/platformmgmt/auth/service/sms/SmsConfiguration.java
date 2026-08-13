package com.dlp.platform.platformmgmt.auth.service.sms;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * SMS 默认装配：InMemorySmsCodeStore（无 Redis 依赖兜底）+ LogSmsSender（provider=log 默认）。
 * provider=aliyun 时由 {@link SmsAliyunConfiguration} 注册 AliyunSmsSender 覆盖 LogSmsSender。
 */
@Configuration
public class SmsConfiguration {

    @Bean
    @ConditionalOnMissingBean(SmsCodeStore.class)
    public InMemorySmsCodeStore inMemorySmsCodeStore() {
        return new InMemorySmsCodeStore();
    }

    @Bean
    @ConditionalOnMissingBean(SmsSender.class)
    @ConditionalOnProperty(prefix = "dlp.auth.sms", name = "provider", havingValue = "log", matchIfMissing = true)
    public LogSmsSender logSmsSender() {
        return new LogSmsSender();
    }
}

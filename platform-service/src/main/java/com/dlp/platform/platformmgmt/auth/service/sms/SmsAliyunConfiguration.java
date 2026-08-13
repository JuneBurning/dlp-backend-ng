package com.dlp.platform.platformmgmt.auth.service.sms;

import com.dlp.platform.common.auth.AuthProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 阿里云短信装配（gated）：
 * 仅当 classpath 有 com.aliyun.dysmsapi20170525.Client 且 dlp.auth.sms.provider=aliyun 时注册 AliyunSmsSender，
 * 覆盖默认 {@link LogSmsSender}。用字符串形式 @ConditionalOnClass 避免 SDK 缺失时的类加载失败。
 */
@Configuration
@ConditionalOnClass(name = "com.aliyun.dysmsapi20170525.Client")
@ConditionalOnProperty(prefix = "dlp.auth.sms", name = "provider", havingValue = "aliyun")
public class SmsAliyunConfiguration {

    @Bean
    public AliyunSmsSender aliyunSmsSender(AuthProperties props) {
        AuthProperties.Sms.Aliyun a = props.sms().aliyun();
        if (a == null || a.accessKeyId() == null || a.accessKeyId().isBlank()
                || a.accessKeySecret() == null || a.accessKeySecret().isBlank()) {
            throw new IllegalStateException("dlp.auth.sms.provider=aliyun 但未配置 accessKeyId/accessKeySecret");
        }
        return new AliyunSmsSender(a.accessKeyId(), a.accessKeySecret(),
                a.endpoint() == null ? "dysmsapi.aliyuncs.com" : a.endpoint(),
                a.signName(), a.templateCode());
    }
}

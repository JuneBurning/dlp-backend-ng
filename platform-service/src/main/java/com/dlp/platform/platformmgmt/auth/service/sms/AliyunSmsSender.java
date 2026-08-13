package com.dlp.platform.platformmgmt.auth.service.sms;

import com.aliyun.dysmsapi20170525.Client;
import com.aliyun.dysmsapi20170525.models.SendSmsRequest;
import com.aliyun.dysmsapi20170525.models.SendSmsResponse;
import com.aliyun.teaopenapi.models.Config;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 阿里云短信下发器（dlp.auth.sms.provider=aliyun 激活）。
 * 通过 dysmsapi20170525 SDK 下发；需配置 AccessKey/SignName/TemplateCode。
 * 由 {@link SmsAliyunConfiguration} 在 classpath 有 SDK 且 provider=aliyun 时装配。
 */
public class AliyunSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(AliyunSmsSender.class);

    private final Client client;
    private final String signName;
    private final String templateCode;

    public AliyunSmsSender(String accessKeyId, String accessKeySecret, String endpoint,
                            String signName, String templateCode) {
        try {
            Config config = new Config()
                    .setAccessKeyId(accessKeyId)
                    .setAccessKeySecret(accessKeySecret)
                    .setEndpoint(endpoint);
            this.client = new Client(config);
            this.signName = signName;
            this.templateCode = templateCode;
        } catch (Exception e) {
            throw new IllegalStateException("初始化阿里云短信客户端失败", e);
        }
    }

    @Override
    public String send(String phoneNumber, String code) {
        try {
            SendSmsRequest req = new SendSmsRequest()
                    .setPhoneNumbers(phoneNumber)
                    .setSignName(signName)
                    .setTemplateCode(templateCode)
                    .setTemplateParam("{\"code\":\"" + code + "\"}");
            SendSmsResponse resp = client.sendSms(req);
            if (resp == null || resp.getBody() == null || !"OK".equalsIgnoreCase(resp.getBody().getCode())) {
                String msg = resp == null || resp.getBody() == null ? "no body" : resp.getBody().getMessage();
                throw new IllegalStateException("阿里云短信下发失败：" + msg);
            }
            log.info("阿里云短信已下发至 {}", mask(phoneNumber));
        } catch (Exception e) {
            throw new IllegalStateException("阿里云短信下发异常", e);
        }
        return null;  // 生产不下发 code
    }

    @Override
    public String provider() {
        return "aliyun";
    }

    private static String mask(String phone) {
        if (phone == null || phone.length() < 7) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}

package com.dlp.platform.platformmgmt.auth.service.sms;

import com.aliyun.dysmsapi20170525.Client;
import com.aliyun.dysmsapi20170525.models.SendSmsRequest;
import com.aliyun.dysmsapi20170525.models.SendSmsResponse;
import com.aliyun.dysmsapi20170525.models.SendSmsResponseBody;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

/**
 * {@link AliyunSmsSender} 单元测试。
 *
 * <p>AliyunSmsSender 在构造期直接 {@code new Client(config)}（无构造器注入接缝），故用
 * Mockito {@link MockedConstruction} 拦截 {@code new Client(...)} 注入 mock 客户端，验证：
 * - send() 在 SDK 返回 code=OK 时返回 null（生产不下发 code）；
 * - send() 在 SDK 返回非 OK 时抛 IllegalStateException；
 * - send() 在 client.sendSms 抛异常时被包装为 IllegalStateException；
 * - provider() 返回 "aliyun"。
 */
class AliyunSmsSenderTest {

    @Test
    void send_okResponse_returnsNull() {
        SendSmsResponseBody body = mock(SendSmsResponseBody.class);
        when(body.getCode()).thenReturn("OK");
        SendSmsResponse resp = mock(SendSmsResponse.class);
        when(resp.getBody()).thenReturn(body);

        try (MockedConstruction<Client> mc = mockConstruction(Client.class, (mockClient, ctx) ->
                when(mockClient.sendSms(any(SendSmsRequest.class))).thenReturn(resp))) {
            AliyunSmsSender sender = new AliyunSmsSender("AKID", "AKS", "dysmsapi.aliyuncs.com", "sign", "tpl");
            // 仅一个 mock client 被构造
            assertThat(mc.constructed()).hasSize(1);

            String result = sender.send("13900001234", "123456");
            assertThat(result).isNull();
        }
    }

    @Test
    void send_nonOkResponse_throwsIllegalState() {
        SendSmsResponseBody body = mock(SendSmsResponseBody.class);
        when(body.getCode()).thenReturn("isv.BUSINESS_LIMIT_CONTROL");
        when(body.getMessage()).thenReturn("业务限流");
        SendSmsResponse resp = mock(SendSmsResponse.class);
        when(resp.getBody()).thenReturn(body);

        try (MockedConstruction<Client> mc = mockConstruction(Client.class, (mockClient, ctx) ->
                when(mockClient.sendSms(any(SendSmsRequest.class))).thenReturn(resp))) {
            AliyunSmsSender sender = new AliyunSmsSender("AKID", "AKS", "dysmsapi.aliyuncs.com", "sign", "tpl");

            assertThatThrownBy(() -> sender.send("13900001234", "123456"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("阿里云短信下发");
        }
    }

    @Test
    void send_nullBody_throwsIllegalState() {
        SendSmsResponse resp = mock(SendSmsResponse.class);
        when(resp.getBody()).thenReturn(null);

        try (MockedConstruction<Client> mc = mockConstruction(Client.class, (mockClient, ctx) ->
                when(mockClient.sendSms(any(SendSmsRequest.class))).thenReturn(resp))) {
            AliyunSmsSender sender = new AliyunSmsSender("AKID", "AKS", "dysmsapi.aliyuncs.com", "sign", "tpl");

            assertThatThrownBy(() -> sender.send("13900001234", "123456"))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void send_sdkThrows_wrapsIllegalState() {
        try (MockedConstruction<Client> mc = mockConstruction(Client.class, (mockClient, ctx) ->
                when(mockClient.sendSms(any(SendSmsRequest.class)))
                        .thenThrow(new RuntimeException("network down")))) {
            AliyunSmsSender sender = new AliyunSmsSender("AKID", "AKS", "dysmsapi.aliyuncs.com", "sign", "tpl");

            assertThatThrownBy(() -> sender.send("13900001234", "123456"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("阿里云短信下发异常");
        }
    }

    @Test
    void provider_isAliyun() {
        SendSmsResponseBody body = mock(SendSmsResponseBody.class);
        when(body.getCode()).thenReturn("OK");
        SendSmsResponse resp = mock(SendSmsResponse.class);
        when(resp.getBody()).thenReturn(body);

        try (MockedConstruction<Client> mc = mockConstruction(Client.class, (mockClient, ctx) ->
                when(mockClient.sendSms(any(SendSmsRequest.class))).thenReturn(resp))) {
            AliyunSmsSender sender = new AliyunSmsSender("AKID", "AKS", "dysmsapi.aliyuncs.com", "sign", "tpl");
            assertThat(sender.provider()).isEqualTo("aliyun");
        }
    }
}

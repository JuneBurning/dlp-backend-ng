package com.dlp.platform.platformmgmt.auth.service.sms;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link LogSmsSender} 单元测试：send 返回 code 本身（dev 回传）；provider 返回 "log"。
 */
class LogSmsSenderTest {

    private final LogSmsSender sender = new LogSmsSender();

    @Test
    void send_returnsCodeForDevResponse() {
        assertThat(sender.send("13900001234", "123456")).isEqualTo("123456");
    }

    @Test
    void provider_isLog() {
        assertThat(sender.provider()).isEqualTo("log");
    }
}

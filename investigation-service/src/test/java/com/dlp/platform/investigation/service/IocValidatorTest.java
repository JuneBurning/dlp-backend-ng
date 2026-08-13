package com.dlp.platform.investigation.service;

import com.dlp.platform.common.enums.IocType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link IocValidator} 单元测试：5 类 IOC 格式校验 + null/blank/未知类型降级。
 * 安全关键（防 IOC 注入），此前零测试。
 */
class IocValidatorTest {

    private final IocValidator validator = new IocValidator();

    static Stream<Arguments> validIocs() {
        return Stream.of(
                Arguments.of(IocType.IP, "192.168.1.1"),
                Arguments.of(IocType.IP, "10.0.0.255"),
                Arguments.of(IocType.DOMAIN, "example.com"),
                Arguments.of(IocType.DOMAIN, "sub.example.co.uk"),
                Arguments.of(IocType.URL, "http://evil.com/path"),
                Arguments.of(IocType.URL, "https://evil.com:8443/x?y=1"),
                Arguments.of(IocType.FILE_HASH, "5d41402abc4b2a76b9719d911017c592"), // MD5
                Arguments.of(IocType.FILE_HASH, "aaf4c61ddcc5e8a2dabede0c9e7ca2b0a4d12c91"), // SHA1
                Arguments.of(IocType.FILE_HASH, "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"), // SHA256
                Arguments.of(IocType.EMAIL, "user@example.com")
        );
    }

    static Stream<Arguments> invalidIocs() {
        return Stream.of(
                Arguments.of(IocType.IP, "999.1.1.1"),
                Arguments.of(IocType.IP, "1.2.3"),
                Arguments.of(IocType.IP, "10.0.0.256"),
                Arguments.of(IocType.DOMAIN, "not_a_domain"),
                Arguments.of(IocType.DOMAIN, "-bad.com"),
                Arguments.of(IocType.URL, "ftp://evil.com"),
                Arguments.of(IocType.URL, "evil.com"),
                Arguments.of(IocType.FILE_HASH, "xyz"),
                Arguments.of(IocType.FILE_HASH, "12345"),
                Arguments.of(IocType.EMAIL, "user@.com"),
                Arguments.of(IocType.EMAIL, "noat.com")
        );
    }

    @ParameterizedTest
    @MethodSource("validIocs")
    void validIocsAccepted(IocType type, String value) {
        assertThat(validator.isValid(type, value)).isTrue();
    }

    @ParameterizedTest
    @MethodSource("invalidIocs")
    void invalidIocsRejected(IocType type, String value) {
        assertThat(validator.isValid(type, value)).isFalse();
    }

    @Test
    void nullTypeReturnsFalse() {
        assertThat(validator.isValid(null, "1.2.3.4")).isFalse();
    }

    @Test
    void nullOrBlankValueReturnsFalse() {
        assertThat(validator.isValid(IocType.IP, null)).isFalse();
        assertThat(validator.isValid(IocType.IP, "")).isFalse();
        assertThat(validator.isValid(IocType.IP, "   ")).isFalse();
    }
}

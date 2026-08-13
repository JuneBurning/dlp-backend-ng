package com.dlp.platform.platformmgmt.auth.service.sms;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.LoginResult;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.SmsSendResponse;
import com.dlp.platform.platformmgmt.auth.repository.MfaTokenEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService;
import com.dlp.platform.platformmgmt.auth.service.AuthService;
import com.dlp.platform.platformmgmt.auth.service.MfaTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * SMS MFA 服务单元测试。覆盖 sendCode（无手机号/覆盖手机号/log 回传 code/aliyun 回传 null+脱敏）、
 * verifyCode（错码累计/正确委托 completeMfaLogin）、maskPhone 边界。
 */
@ExtendWith(MockitoExtension.class)
class SmsMfaServiceTest {

    @Mock SmsCodeStore store;
    @Mock SmsSender sender;
    @Mock MfaTokenService mfaTokenService;
    @Mock AuthService authService;
    @Mock UserJpaRepository userRepo;
    @Mock AuditLogService auditLog;

    private AuthProperties props;
    private SmsMfaService service;

    @BeforeEach
    void setup() {
        AuthProperties.Sms sms = new AuthProperties.Sms(false, "log", 6, 300, 60, null);
        props = new AuthProperties("dlp-platform-secret-change-me-please-32bytes", 3600, 86400, null, null, null, sms);
        service = new SmsMfaService(store, sender, mfaTokenService, authService, userRepo, auditLog, props);
    }

    private MfaTokenEntity token(String userId) {
        MfaTokenEntity t = new MfaTokenEntity();
        t.setId("mt-1");
        t.setUserId(userId);
        t.setTenantId("t-default");
        t.setConsumed(false);
        t.setFailures(0);
        t.setExpiresAt(Instant.now().plusSeconds(300));
        return t;
    }

    private UserEntity userWithPhone(String username, String phone) {
        UserEntity u = new UserEntity();
        u.setId("u-" + username);
        u.setTenantId("t-default");
        u.setUsername(username);
        u.setPhone(phone);
        return u;
    }

    @Test
    void sendCode_noPhone_throws() {
        when(mfaTokenService.findValid("mt")).thenReturn(token("u-alice"));
        when(userRepo.findById("u-alice")).thenReturn(Optional.of(userWithPhone("alice", null)));
        assertThatThrownBy(() -> service.sendCode("mt", null, "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.BUSINESS_RULE_VIOLATED);
        verify(store, never()).store(any(), any(), anyInt(), anyInt());
    }

    @Test
    void sendCode_phoneOverrideUsedWhenProvided() {
        when(mfaTokenService.findValid("mt")).thenReturn(token("u-alice"));
        when(userRepo.findById("u-alice")).thenReturn(Optional.of(userWithPhone("alice", "10000000000")));
        when(sender.send(eq("13900001234"), anyString())).thenReturn(null);

        SmsSendResponse out = service.sendCode("mt", "13900001234", "1.1.1.1", "ua");
        // override 号码被使用并脱敏
        assertThat(out.maskedPhone()).isEqualTo("139****1234");
        verify(sender).send(eq("13900001234"), anyString());
    }

    @Test
    void sendCode_logSender_returnsCodeInResponse() {
        when(mfaTokenService.findValid("mt")).thenReturn(token("u-alice"));
        when(userRepo.findById("u-alice")).thenReturn(Optional.of(userWithPhone("alice", "13900001234")));
        // log provider 下发后回传 code 本身
        when(sender.send(eq("13900001234"), anyString())).thenAnswer(inv -> inv.<String>getArgument(1));

        SmsSendResponse out = service.sendCode("mt", null, "1.1.1.1", "ua");
        // code 为 6 位数字
        assertThat(out.code()).matches("\\d{6}");
        assertThat(out.maskedPhone()).isEqualTo("139****1234");
        assertThat(out.expireSeconds()).isEqualTo(300);
        // 存入 store 的 code 与回传一致
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(store).store(eq("mt"), codeCaptor.capture(), eq(300), eq(60));
        assertThat(out.code()).isEqualTo(codeCaptor.getValue());
    }

    @Test
    void sendCode_aliyunSender_returnsNullCode() {
        when(mfaTokenService.findValid("mt")).thenReturn(token("u-alice"));
        when(userRepo.findById("u-alice")).thenReturn(Optional.of(userWithPhone("alice", "13900001234")));
        when(sender.send(eq("13900001234"), anyString())).thenReturn(null);

        SmsSendResponse out = service.sendCode("mt", null, "1.1.1.1", "ua");
        assertThat(out.code()).isNull();
        assertThat(out.maskedPhone()).isEqualTo("139****1234");
    }

    @Test
    void verifyCode_wrongCode_recordsFailureAndThrows() {
        MfaTokenEntity t = token("u-alice");
        when(mfaTokenService.findValid("mt")).thenReturn(t);
        when(userRepo.findById("u-alice")).thenReturn(Optional.of(userWithPhone("alice", "13900001234")));
        when(store.verify("mt", "000000", 300)).thenReturn(false);
        when(mfaTokenService.recordFailure(t)).thenReturn(1);

        assertThatThrownBy(() -> service.verifyCode("mt", null, "000000", "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
        verify(authService, never()).completeMfaLogin(any(), any(), any());
    }

    @Test
    void verifyCode_correct_delegatesToAuthService() {
        MfaTokenEntity t = token("u-alice");
        when(mfaTokenService.findValid("mt")).thenReturn(t);
        when(userRepo.findById("u-alice")).thenReturn(Optional.of(userWithPhone("alice", "13900001234")));
        when(store.verify("mt", "123456", 300)).thenReturn(true);
        LoginResult result = new LoginResult("at", "rt", 3600, 86400, null, null);
        when(authService.completeMfaLogin("mt", "1.1.1.1", "ua")).thenReturn(result);

        LoginResult out = service.verifyCode("mt", null, "123456", "1.1.1.1", "ua");
        assertThat(out).isSameAs(result);
    }

    @Test
    void maskPhone_shortOrNull_returnsMask() {
        assertThat(SmsMfaService.maskPhone(null)).isEqualTo("***");
        assertThat(SmsMfaService.maskPhone("123")).isEqualTo("***");
        assertThat(SmsMfaService.maskPhone("13900001234")).isEqualTo("139****1234");
    }
}

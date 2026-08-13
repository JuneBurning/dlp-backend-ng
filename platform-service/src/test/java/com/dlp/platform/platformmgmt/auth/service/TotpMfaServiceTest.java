package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.auth.AesGcmEncryptor;
import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.auth.TotpService;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.MfaBindResponse;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.MfaEnrollResponse;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserMfaEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserMfaJpaRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * TOTP MFA 服务单元测试。真实 AesGcmEncryptor/ObjectMapper（验证加解密回环）+ mock TotpService
 * 与 UserMfaJpaRepository。TotpService 自身有平台级测试，此处只验证 TotpMfaService 的自有逻辑：
 * enroll 不落库、bind 加密落库/re-bind 覆盖/恢复码 JSON 序列化、verifyCode/consumeRecovery/status/disable。
 */
@ExtendWith(MockitoExtension.class)
class TotpMfaServiceTest {

    private static final String SECRET_KEY = "dlp-mfa-secret-change-me-please-32bytes";

    @Mock UserMfaJpaRepository mfaRepo;
    @Mock TotpService totp;

    private final AesGcmEncryptor aes = new AesGcmEncryptor(SECRET_KEY);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AuthProperties authProps = new AuthProperties(
            "dlp-platform-secret-change-me-please-32bytes", 3600, 86400, null,
            new AuthProperties.Mfa("DLP-Security", 300L, SECRET_KEY), null, null);

    private TotpMfaService service;
    private UserEntity user;

    @BeforeEach
    void setup() {
        service = new TotpMfaService(mfaRepo, totp, aes, authProps, objectMapper);
        user = new UserEntity();
        user.setId("u-alice");
        user.setTenantId("t-default");
        user.setUsername("alice");
        user.setMfaEnabled(false);
    }

    @Test
    void enroll_returnsUriAndSecret_noPersistence() {
        when(totp.generateSecret()).thenReturn("THE-SECRET");
        when(totp.generateQrCodeUri("DLP-Security", "alice", "THE-SECRET")).thenReturn("otpauth://totp/x");

        MfaEnrollResponse out = service.enroll(user);
        assertThat(out.secret()).isEqualTo("THE-SECRET");
        assertThat(out.qrCodeUri()).isEqualTo("otpauth://totp/x");
        verify(mfaRepo, never()).save(any());
    }

    @Test
    void bind_nullSecretOrCode_throws() {
        assertThatThrownBy(() -> service.bind(user, null, "123456"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.bind(user, "SECRET", "  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bind_wrongCode_throws_noSave() {
        when(totp.verifyCode("SECRET", "000000")).thenReturn(false);
        assertThatThrownBy(() -> service.bind(user, "SECRET", "000000"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(mfaRepo, never()).save(any());
    }

    @Test
    void bind_correctCode_newRecord_persistsEncryptedSecretAndReturns10RecoveryCodes() {
        when(totp.verifyCode("SECRET", "123456")).thenReturn(true);
        when(mfaRepo.findByUserId("u-alice")).thenReturn(Optional.empty());
        when(mfaRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        MfaBindResponse out = service.bind(user, "SECRET", "123456");
        assertThat(out.recoveryCodes()).hasSize(10);

        ArgumentCaptor<UserMfaEntity> captor = ArgumentCaptor.forClass(UserMfaEntity.class);
        verify(mfaRepo).save(captor.capture());
        UserMfaEntity saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo("u-alice");
        assertThat(saved.isEnabled()).isTrue();
        assertThat(saved.getMfaType()).isEqualTo("totp");
        // 密钥以密文存储，可解出原文
        assertThat(saved.getTotpSecret()).isNotEqualTo("SECRET");
        assertThat(aes.decrypt(saved.getTotpSecret())).isEqualTo("SECRET");
        // 恢复码以密文存储且可解回 10 个
        assertThat(saved.getBackupCodes()).isNotBlank();
        assertThat(fromJson(aes.decrypt(saved.getBackupCodes()))).hasSize(10);
        assertThat(user.isMfaEnabled()).isTrue();
    }

    @Test
    void bind_correctCode_existingRecord_overwritesSecretKeepingId() {
        when(totp.verifyCode("NEW-SECRET", "123456")).thenReturn(true);
        UserMfaEntity existing = existingMfa(aes.encrypt("OLD-SECRET"), aes.encrypt(toJson(List.of("aaaaa-bbbbb"))));
        when(mfaRepo.findByUserId("u-alice")).thenReturn(Optional.of(existing));
        when(mfaRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.bind(user, "NEW-SECRET", "123456");
        ArgumentCaptor<UserMfaEntity> captor = ArgumentCaptor.forClass(UserMfaEntity.class);
        verify(mfaRepo).save(captor.capture());
        // 同一实体被覆盖（id 保留），新密钥可解出
        assertThat(captor.getValue().getId()).isEqualTo("mfa-1");
        assertThat(aes.decrypt(captor.getValue().getTotpSecret())).isEqualTo("NEW-SECRET");
    }

    @Test
    void verifyCode_notEnrolled_returnsFalse() {
        when(mfaRepo.findByUserIdAndEnabledTrue("u-alice")).thenReturn(Optional.empty());
        assertThat(service.verifyCode(user, "123456")).isFalse();
    }

    @Test
    void verifyCode_wrongCode_returnsFalseAndNoSave() {
        UserMfaEntity mfa = existingMfa(aes.encrypt("SECRET"), aes.encrypt("[]"));
        mfa.setEnabled(true);
        when(mfaRepo.findByUserIdAndEnabledTrue("u-alice")).thenReturn(Optional.of(mfa));
        when(totp.verifyCode("SECRET", "000000")).thenReturn(false);
        assertThat(service.verifyCode(user, "000000")).isFalse();
        verify(mfaRepo, never()).save(any());
    }

    @Test
    void verifyCode_correctCode_returnsTrueAndUpdatesLastUsed() {
        UserMfaEntity mfa = existingMfa(aes.encrypt("SECRET"), aes.encrypt("[]"));
        mfa.setEnabled(true);
        when(mfaRepo.findByUserIdAndEnabledTrue("u-alice")).thenReturn(Optional.of(mfa));
        when(totp.verifyCode("SECRET", "123456")).thenReturn(true);
        assertThat(service.verifyCode(user, "123456")).isTrue();
        verify(mfaRepo).save(argThat(m -> m.getLastUsedAt() != null));
    }

    @Test
    void consumeRecovery_nullOrBlank_returnsFalse() {
        assertThat(service.consumeRecovery(user, null)).isFalse();
        assertThat(service.consumeRecovery(user, "  ")).isFalse();
    }

    @Test
    void consumeRecovery_notEnrolled_returnsFalse() {
        when(mfaRepo.findByUserIdAndEnabledTrue("u-alice")).thenReturn(Optional.empty());
        assertThat(service.consumeRecovery(user, "aaaaa-bbbbb")).isFalse();
    }

    @Test
    void consumeRecovery_hit_removesAndPersists() {
        List<String> codes = List.of("aaaaa-bbbbb", "ccccc-ddddd");
        UserMfaEntity mfa = existingMfa(aes.encrypt("S"), aes.encrypt(toJson(codes)));
        mfa.setEnabled(true);
        when(mfaRepo.findByUserIdAndEnabledTrue("u-alice")).thenReturn(Optional.of(mfa));
        when(mfaRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        boolean ok = service.consumeRecovery(user, "aaaaa-bbbbb");
        assertThat(ok).isTrue();
        ArgumentCaptor<UserMfaEntity> captor = ArgumentCaptor.forClass(UserMfaEntity.class);
        verify(mfaRepo).save(captor.capture());
        List<String> remaining = fromJson(aes.decrypt(captor.getValue().getBackupCodes()));
        assertThat(remaining).containsExactly("ccccc-ddddd");
    }

    @Test
    void consumeRecovery_miss_returnsFalseNoSave() {
        List<String> codes = List.of("aaaaa-bbbbb");
        UserMfaEntity mfa = existingMfa(aes.encrypt("S"), aes.encrypt(toJson(codes)));
        mfa.setEnabled(true);
        when(mfaRepo.findByUserIdAndEnabledTrue("u-alice")).thenReturn(Optional.of(mfa));
        assertThat(service.consumeRecovery(user, "zzzzz-zzzzz")).isFalse();
        verify(mfaRepo, never()).save(any());
    }

    @Test
    void status_notEnrolled_disabled() {
        when(mfaRepo.findByUserIdAndEnabledTrue("u-alice")).thenReturn(Optional.empty());
        TotpMfaService.MfaStatus s = service.status(user);
        assertThat(s.enabled()).isFalse();
    }

    @Test
    void status_enrolled_enabled() {
        UserMfaEntity mfa = existingMfa(aes.encrypt("S"), aes.encrypt("[]"));
        mfa.setEnabled(true);
        when(mfaRepo.findByUserIdAndEnabledTrue("u-alice")).thenReturn(Optional.of(mfa));
        TotpMfaService.MfaStatus s = service.status(user);
        assertThat(s.enabled()).isTrue();
        assertThat(s.mfaType()).isEqualTo("totp");
    }

    @Test
    void disable_clearsSecretAndBackupCodes() {
        UserMfaEntity mfa = existingMfa(aes.encrypt("S"), aes.encrypt("[]"));
        when(mfaRepo.findByUserId("u-alice")).thenReturn(Optional.of(mfa));
        service.disable(user);
        ArgumentCaptor<UserMfaEntity> captor = ArgumentCaptor.forClass(UserMfaEntity.class);
        verify(mfaRepo).save(captor.capture());
        assertThat(captor.getValue().isEnabled()).isFalse();
        assertThat(captor.getValue().getTotpSecret()).isNull();
        assertThat(captor.getValue().getBackupCodes()).isNull();
        assertThat(user.isMfaEnabled()).isFalse();
    }

    private UserMfaEntity existingMfa(String totpSecret, String backupCodes) {
        UserMfaEntity m = new UserMfaEntity();
        m.setId("mfa-1");
        m.setUserId("u-alice");
        m.setTenantId("t-default");
        m.setMfaType("totp");
        m.setTotpSecret(totpSecret);
        m.setBackupCodes(backupCodes);
        m.setEnabled(true);
        return m;
    }

    private String toJson(List<String> codes) {
        try {
            return objectMapper.writeValueAsString(codes);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private List<String> fromJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}

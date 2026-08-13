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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * TOTP MFA 服务（移植自 tmp-auth-jar 的 TotpService + MfaService.bindTotp 语义）。
 * enroll 不落库（仅生成密钥 + otpauth URI 给前端渲染 QR）；bind 验码通过后 AES 加密密钥落库 +
 * 生成 10 个恢复码加密存储；verify 解密密钥调 {@link TotpService#verifyCode}，或消费恢复码兜底。
 */
@Service
public class TotpMfaService {

    private static final int RECOVERY_CODE_COUNT = 10;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] HEX = "0123456789abcdefghijklmnopqrstuvwxyz".toCharArray();

    private final UserMfaJpaRepository mfaRepo;
    private final TotpService totp;
    private final AesGcmEncryptor aes;
    private final AuthProperties authProps;
    private final ObjectMapper objectMapper;

    public TotpMfaService(UserMfaJpaRepository mfaRepo, TotpService totp, AesGcmEncryptor aes,
                          AuthProperties authProps, ObjectMapper objectMapper) {
        this.mfaRepo = mfaRepo;
        this.totp = totp;
        this.aes = aes;
        this.authProps = authProps;
        this.objectMapper = objectMapper;
    }

    /** 生成密钥 + otpauth URI（不落库；绑定成功后才持久化）。 */
    public MfaEnrollResponse enroll(UserEntity user) {
        String secret = totp.generateSecret();
        String issuer = authProps.mfa().totpIssuer();
        String uri = totp.generateQrCodeUri(issuer, user.getUsername(), secret);
        return new MfaEnrollResponse(uri, secret);
    }

    /** 绑定：校验码通过后加密密钥 + 恢复码落库，返回一次性明文恢复码。 */
    @Transactional
    public MfaBindResponse bind(UserEntity user, String secret, String code) {
        if (secret == null || secret.isBlank() || code == null || code.isBlank()) {
            throw new IllegalArgumentException("secret 与 code 必填");
        }
        if (!totp.verifyCode(secret, code)) {
            throw new IllegalArgumentException("验证码错误，请重试");
        }
        List<String> recoveryCodes = generateRecoveryCodes();
        UserMfaEntity mfa = mfaRepo.findByUserId(user.getId()).orElseGet(UserMfaEntity::new);
        boolean isNew = mfa.getId() == null;
        if (isNew) {
            mfa.setId(UUID.randomUUID().toString());
            mfa.setUserId(user.getId());
            mfa.setTenantId(user.getTenantId());
            mfa.setCreatedAt(Instant.now());
        }
        mfa.setMfaType("totp");
        mfa.setTotpSecret(aes.encrypt(secret));
        mfa.setBackupCodes(aes.encrypt(toJson(recoveryCodes)));
        mfa.setEnabled(true);
        mfa.setBoundAt(Instant.now());
        mfa.setUpdatedAt(Instant.now());
        mfaRepo.save(mfa);
        user.setMfaEnabled(true);
        user.setUpdatedAt(Instant.now());
        return new MfaBindResponse(recoveryCodes);
    }

    /** 校验 TOTP 码（成功不消费恢复码）。 */
    public boolean verifyCode(UserEntity user, String code) {
        UserMfaEntity mfa = mfaRepo.findByUserIdAndEnabledTrue(user.getId()).orElse(null);
        if (mfa == null || mfa.getTotpSecret() == null) {
            return false;
        }
        String secret = aes.decrypt(mfa.getTotpSecret());
        boolean ok = totp.verifyCode(secret, code);
        if (ok) {
            mfa.setLastUsedAt(Instant.now());
            mfa.setUpdatedAt(Instant.now());
            mfaRepo.save(mfa);
        }
        return ok;
    }

    /** 消费恢复码（命中则从列表移除并回写）。 */
    @Transactional
    public boolean consumeRecovery(UserEntity user, String recoveryCode) {
        if (recoveryCode == null || recoveryCode.isBlank()) {
            return false;
        }
        UserMfaEntity mfa = mfaRepo.findByUserIdAndEnabledTrue(user.getId()).orElse(null);
        if (mfa == null || mfa.getBackupCodes() == null) {
            return false;
        }
        List<String> codes = new ArrayList<>(fromJson(aes.decrypt(mfa.getBackupCodes())));
        boolean removed = codes.remove(recoveryCode);
        if (removed) {
            mfa.setBackupCodes(aes.encrypt(toJson(codes)));
            mfa.setLastUsedAt(Instant.now());
            mfa.setUpdatedAt(Instant.now());
            mfaRepo.save(mfa);
        }
        return removed;
    }

    /** 用户是否已启用 MFA（UserMfaEntity 存在且 enabled）。 */
    public boolean isUserEnrolled(UserEntity user) {
        return mfaRepo.findByUserIdAndEnabledTrue(user.getId()).isPresent();
    }

    /** MFA 状态：是否绑定、类型、绑定时间。供 GET /api/auth/mfa/status 展示绑定页状态。 */
    public MfaStatus status(UserEntity user) {
        return mfaRepo.findByUserIdAndEnabledTrue(user.getId())
                .map(mfa -> new MfaStatus(true, mfa.getMfaType(), mfa.getBoundAt()))
                .orElseGet(() -> new MfaStatus(false, null, null));
    }

    /** MFA 状态值对象（TotpMfaService 与 AuthApi.MfaStatusResponse 共享形状）。 */
    public record MfaStatus(boolean enabled, String mfaType, Instant boundAt) {
    }

    /** 关闭 MFA：清空密钥与恢复码，置 enabled=false。 */
    @Transactional
    public void disable(UserEntity user) {
        mfaRepo.findByUserId(user.getId()).ifPresent(mfa -> {
            mfa.setEnabled(false);
            mfa.setTotpSecret(null);
            mfa.setBackupCodes(null);
            mfa.setUpdatedAt(Instant.now());
            mfaRepo.save(mfa);
        });
        user.setMfaEnabled(false);
    }

    private List<String> generateRecoveryCodes() {
        List<String> codes = new ArrayList<>(RECOVERY_CODE_COUNT);
        for (int i = 0; i < RECOVERY_CODE_COUNT; i++) {
            codes.add(randomCode(5) + "-" + randomCode(5));
        }
        return codes;
    }

    private static String randomCode(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(HEX[RANDOM.nextInt(HEX.length)]);
        }
        return sb.toString();
    }

    private String toJson(List<String> codes) {
        try {
            return objectMapper.writeValueAsString(codes);
        } catch (Exception e) {
            throw new IllegalStateException("序列化恢复码失败", e);
        }
    }

    private List<String> fromJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            throw new IllegalStateException("反序列化恢复码失败", e);
        }
    }
}

package com.dlp.platform.platformmgmt.auth.service.sms;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.SmsSendResponse;
import com.dlp.platform.platformmgmt.auth.repository.MfaTokenEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService.AuditFact;
import com.dlp.platform.platformmgmt.auth.service.AuthService;
import com.dlp.platform.platformmgmt.auth.service.MfaTokenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;

/**
 * SMS MFA 服务（gated + 内存兜底）。
 * /mfa/sms/send：凭 mfaToken 读用户手机号（或请求体覆盖）→ 生成 6 位码 → 存 SmsCodeStore → SmsSender 下发。
 * /mfa/sms/verify：校验码通过后委托 {@link AuthService#completeMfaLogin} 签发真实 token。
 * 失败累计走 {@link MfaTokenService#recordFailure}。
 */
@Service
public class SmsMfaService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SmsCodeStore store;
    private final SmsSender sender;
    private final MfaTokenService mfaTokenService;
    private final AuthService authService;
    private final UserJpaRepository userRepo;
    private final AuditLogService auditLog;
    private final AuthProperties props;

    public SmsMfaService(SmsCodeStore store, SmsSender sender, MfaTokenService mfaTokenService,
                          AuthService authService, UserJpaRepository userRepo,
                          AuditLogService auditLog, AuthProperties props) {
        this.store = store;
        this.sender = sender;
        this.mfaTokenService = mfaTokenService;
        this.authService = authService;
        this.userRepo = userRepo;
        this.auditLog = auditLog;
        this.props = props;
    }

    @Transactional
    public SmsSendResponse sendCode(String mfaToken, String phoneNumberOverride, String operatorIp, String userAgent) {
        MfaTokenEntity token = mfaTokenService.findValid(mfaToken);
        UserEntity user = userRepo.findById(token.getUserId())
                .orElseThrow(() -> new PlatformException(ErrorCode.AUTH_FAILED, "mfaToken 关联用户不存在"));
        String phone = (phoneNumberOverride != null && !phoneNumberOverride.isBlank())
                ? phoneNumberOverride : user.getPhone();
        if (phone == null || phone.isBlank()) {
            throw new PlatformException(ErrorCode.BUSINESS_RULE_VIOLATED, "用户未绑定手机号，无法发送短信验证码");
        }
        int len = props.sms().codeLength();
        int expire = props.sms().expireSeconds();
        String code = generateCode(len);
        store.store(mfaToken, code, expire, props.sms().sendIntervalSeconds());
        String sentCode = sender.send(phone, code);  // log provider 返回 code；aliyun 返回 null
        auditLog.record(AuditFact.success(user.getTenantId(), user.getUsername(), operatorIp, userAgent,
                "mfa_sms_send", user.getUsername(), null, null));
        return new SmsSendResponse(maskPhone(phone), sentCode, expire);
    }

    @Transactional
    public com.dlp.platform.platformmgmt.auth.api.AuthApi.LoginResult verifyCode(
            String mfaToken, String phoneNumber, String code, String operatorIp, String userAgent) {
        MfaTokenEntity token = mfaTokenService.findValid(mfaToken);
        UserEntity user = userRepo.findById(token.getUserId())
                .orElseThrow(() -> new PlatformException(ErrorCode.AUTH_FAILED, "mfaToken 关联用户不存在"));
        int expire = props.sms().expireSeconds();
        if (!store.verify(mfaToken, code, expire)) {
            int fails = mfaTokenService.recordFailure(token);
            auditLog.record(AuditFact.failure(user.getTenantId(), user.getUsername(), operatorIp, userAgent,
                    "mfa_sms_verify", user.getUsername(), "短信验证码错误（第 " + fails + " 次）"));
            throw new PlatformException(ErrorCode.AUTH_FAILED, "验证码错误");
        }
        return authService.completeMfaLogin(mfaToken, operatorIp, userAgent);
    }

    private String generateCode(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }

    static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}

package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.platformmgmt.auth.api.AuthApi;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.ChangePasswordRequest;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.UserInfo;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService.AuditFact;
import com.dlp.platform.platformmgmt.auth.web.CurrentUser;
import com.dlp.platform.platformmgmt.auth.web.CurrentUserHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 当前登录用户信息与权限码（对接 /api/user/info、/api/auth/codes、/api/user/password/change）。
 * 标准 RBAC：roles 与权限码均从 user_roles/role_permissions 聚合（不再用单值 role）。
 */
@Service
public class UserAccessService {

    private final UserJpaRepository userRepo;
    private final PermissionService permissionService;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLog;

    public UserAccessService(UserJpaRepository userRepo, PermissionService permissionService,
                             PasswordEncoder passwordEncoder, AuditLogService auditLog) {
        this.userRepo = userRepo;
        this.permissionService = permissionService;
        this.passwordEncoder = passwordEncoder;
        this.auditLog = auditLog;
    }

    public UserInfo currentUserInfo() {
        CurrentUser cu = CurrentUserHolder.require();
        UserEntity user = userRepo.findById(cu.userId())
                .orElseThrow(() -> new NotFoundException("用户不存在：" + cu.userId()));
        List<String> roles = permissionService.rolesOf(cu.userId(), cu.tenantId());
        return new UserInfo(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                user.getAvatar() == null ? "" : user.getAvatar(),
                roles,
                UserService.joinLabels(roles),
                homePath(),
                ""
        );
    }

    public List<String> currentAccessCodes() {
        CurrentUser cu = CurrentUserHolder.require();
        return new ArrayList<>(permissionService.permissionsOf(cu.userId(), cu.tenantId()));
    }

    /**
     * 个人中心改密（对接 POST /api/user/password/change）：
     * 校验旧密码 → 复杂度校验 → BCrypt 重哈希落库 → 审计。旧密码错误抛 AUTH_FAILED（与登录同消息风格）。
     */
    @Transactional
    public void changePassword(ChangePasswordRequest req) {
        CurrentUser cu = CurrentUserHolder.require();
        UserEntity user = userRepo.findById(cu.userId())
                .orElseThrow(() -> new NotFoundException("用户不存在：" + cu.userId()));
        if (req == null || req.oldPassword() == null || req.newPassword() == null) {
            throw new BusinessRuleException(ErrorCode.VALIDATION_FAILED, "旧密码与新密码必填");
        }
        if (!passwordEncoder.matches(req.oldPassword(), user.getPasswordHash())) {
            auditLog.record(AuditFact.failure(user.getTenantId(), user.getUsername(), null, null,
                    "change_password", user.getUsername(), "旧密码错误"));
            throw new BusinessRuleException(ErrorCode.AUTH_FAILED, "旧密码错误");
        }
        UserService.validatePasswordComplexity(req.newPassword());
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.setUpdatedAt(Instant.now());
        userRepo.save(user);
        auditLog.record(AuditFact.success(user.getTenantId(), user.getUsername(), null, null,
                "change_password", user.getUsername(), null, null));
    }

    private String homePath() {
        // 登录后统一跳转 DLP 仪表盘（与前端 auth store 跳转一致）
        return "/dlp-dashboard/index";
    }
}

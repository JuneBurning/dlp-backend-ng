package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.platformmgmt.auth.api.UserApi;
import com.dlp.platform.platformmgmt.auth.api.UserApi.CreateUserPayload;
import com.dlp.platform.platformmgmt.auth.api.UserApi.SystemUser;
import com.dlp.platform.platformmgmt.auth.api.UserApi.UpdateUserPayload;
import com.dlp.platform.platformmgmt.auth.repository.RoleJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleId;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService.AuditFact;
import com.dlp.platform.platformmgmt.auth.web.CurrentUser;
import com.dlp.platform.platformmgmt.auth.web.CurrentUserHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 用户管理服务（对接 /dlp/users）。按 tenantId 隔离（Req 13.1）。
 * 标准 RBAC：用户-角色多对多，create/update 操作 platform_user_roles，支持多角色。
 */
@Service
public class UserService {

    private final UserJpaRepository userRepo;
    private final UserRoleJpaRepository userRoleRepo;
    private final RoleJpaRepository roleRepo;
    private final PasswordEncoder passwordEncoder;
    private final TenantGuard guard;
    private final AuditLogService auditLog;

    public UserService(UserJpaRepository userRepo, UserRoleJpaRepository userRoleRepo,
                      RoleJpaRepository roleRepo, PasswordEncoder passwordEncoder,
                      TenantGuard guard, AuditLogService auditLog) {
        this.userRepo = userRepo;
        this.userRoleRepo = userRoleRepo;
        this.roleRepo = roleRepo;
        this.passwordEncoder = passwordEncoder;
        this.guard = guard;
        this.auditLog = auditLog;
    }

    public UserApi.UserListResult list(int page, int pageSize, String keyword, String role, String status, String mfaEnabled) {
        String tenantId = TenantContextHolder.requireTenantId();
        List<UserEntity> allTenant = userRepo.findByTenantId(tenantId);
        UserApi.UserStats stats = computeStats(allTenant);

        // 按角色过滤：取该角色下的 userId 集合
        Set<String> userIdsForRole = null;
        if (role != null && !role.isBlank()) {
            userIdsForRole = new HashSet<>(userRoleRepo.findByTenantIdAndRoleId(tenantId, role).stream()
                    .map(e -> e.getUserId()).toList());
        }
        final Set<String> roleFilter = userIdsForRole;
        List<UserEntity> filtered = allTenant.stream()
                .filter(e -> keyword == null || keyword.isBlank() || matchesKeyword(e, keyword))
                .filter(e -> roleFilter == null || roleFilter.contains(e.getId()))
                .filter(e -> status == null || status.isBlank() || status.equalsIgnoreCase(e.getStatus()))
                .filter(e -> mfaEnabled == null || mfaEnabled.isBlank() || e.isMfaEnabled() == "true".equalsIgnoreCase(mfaEnabled))
                .sorted(Comparator.comparing(UserEntity::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .toList();
        long total = filtered.size();
        int p = page <= 0 ? 1 : page;
        int s = pageSize <= 0 ? 20 : Math.min(100, pageSize);

        // 批量查角色避免 N+1
        Set<String> userIds = new HashSet<>();
        filtered.forEach(e -> userIds.add(e.getId()));
        Map<String, List<String>> rolesByUser = loadRolesByUser(tenantId, userIds);

        List<SystemUser> items = filtered.stream().skip((long) (p - 1) * s).limit(s)
                .map(e -> toDto(e, rolesByUser.getOrDefault(e.getId(), List.of()))).toList();
        return new UserApi.UserListResult(items, total, stats);
    }

    public SystemUser getById(String id) {
        UserEntity e = loadTenantUser(id);
        String tenantId = TenantContextHolder.requireTenantId();
        List<String> roles = userRoleRepo.findByUserIdAndTenantId(id, tenantId).stream()
                .map(a -> a.getRoleId()).toList();
        return toDto(e, roles);
    }

    @Transactional
    public SystemUser create(CreateUserPayload payload, String ip, String userAgent) {
        String tenantId = TenantContextHolder.requireTenantId();
        if (userRepo.existsByUsername(payload.username())) {
            throw new BusinessRuleException(ErrorCode.DUPLICATE, "用户名已存在：" + payload.username());
        }
        validatePasswordComplexity(payload.password());
        validateRolesExist(payload.roles(), tenantId);
        Instant now = Instant.now();
        UserEntity e = new UserEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(tenantId);
        e.setUsername(payload.username());
        e.setPasswordHash(passwordEncoder.encode(payload.password()));
        e.setRealName(payload.fullName());
        e.setEmail(payload.email());
        e.setPhone(payload.phone());
        e.setDepartment(payload.department());
        e.setStatus("active");
        e.setMfaEnabled(false);
        e.setLoginFailCount(0);
        e.setRiskScore(0);
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        userRepo.save(e);
        replaceUserRoles(tenantId, e.getId(), payload.roles(), now);
        SystemUser dto = toDto(e, payload.roles());
        auditLog.record(AuditFact.success(tenantId, currentOperator(), ip, userAgent, "create_user", payload.username(), null, dto));
        return dto;
    }

    @Transactional
    public SystemUser update(String id, UpdateUserPayload payload, String ip, String userAgent) {
        UserEntity e = loadTenantUser(id);
        String tenantId = e.getTenantId();
        List<String> beforeRoles = userRoleRepo.findByUserIdAndTenantId(id, tenantId).stream()
                .map(a -> a.getRoleId()).toList();
        SystemUser before = toDto(e, beforeRoles);

        if (payload.fullName() != null) e.setRealName(payload.fullName());
        if (payload.email() != null) e.setEmail(payload.email());
        if (payload.phone() != null) e.setPhone(payload.phone());
        if (payload.department() != null) e.setDepartment(payload.department());
        if (payload.status() != null) e.setStatus(payload.status());
        List<String> roles = beforeRoles;
        if (payload.roles() != null) {
            validateRolesExist(payload.roles(), tenantId);
            replaceUserRoles(tenantId, id, payload.roles(), Instant.now());
            roles = payload.roles();
        }
        e.setUpdatedAt(Instant.now());
        userRepo.save(e);
        SystemUser after = toDto(e, roles);
        auditLog.record(AuditFact.success(tenantId, currentOperator(), ip, userAgent, "update_user", e.getUsername(), before, after));
        return after;
    }

    @Transactional
    public void delete(String id, String ip, String userAgent) {
        UserEntity e = loadTenantUser(id);
        String tenantId = e.getTenantId();
        List<String> beforeRoles = userRoleRepo.findByUserIdAndTenantId(id, tenantId).stream()
                .map(a -> a.getRoleId()).toList();
        SystemUser before = toDto(e, beforeRoles);
        userRoleRepo.deleteByTenantIdAndUserId(tenantId, id);
        userRepo.delete(e);
        auditLog.record(AuditFact.success(tenantId, currentOperator(), ip, userAgent, "delete_user", e.getUsername(), before, null));
    }

    /**
     * 分配角色给用户（Req 12.3/12.4）：用户/角色须存在且未重复分配，否则拒绝。
     * 替代旧 platformmgmt.service.PlatformService.assignRole。返回用户当前全部角色。
     */
    @Transactional
    public UserApi.AssignRolesResult assignRolesToUser(String userId, List<String> roleIds, String ip, String userAgent) {
        UserEntity user = loadTenantUser(userId);
        String tenantId = user.getTenantId();
        for (String roleId : roleIds) {
            if (roleRepo.findByIdAndTenantId(roleId, tenantId).isEmpty()) {
                throw new BusinessRuleException(ErrorCode.NOT_FOUND, "角色不存在：" + roleId);
            }
        }
        Instant now = Instant.now();
        for (String roleId : roleIds) {
            if (userRoleRepo.existsById(new UserRoleId(userId, roleId, tenantId))) {
                throw new BusinessRuleException(ErrorCode.DUPLICATE, "角色分配关系已存在：" + roleId);
            }
        }
        for (String roleId : roleIds) {
            UserRoleEntity ur = new UserRoleEntity();
            ur.setUserId(userId); ur.setRoleId(roleId); ur.setTenantId(tenantId);
            ur.setAssignedAt(now);
            userRoleRepo.save(ur);
        }
        List<String> roles = userRoleRepo.findByUserIdAndTenantId(userId, tenantId).stream()
                .map(a -> a.getRoleId()).toList();
        auditLog.record(AuditFact.success(tenantId, currentOperator(), ip, userAgent, "assign_roles", userId, null, roles));
        return new UserApi.AssignRolesResult(userId, roles);
    }

    private void replaceUserRoles(String tenantId, String userId, List<String> roleIds, Instant now) {
        userRoleRepo.deleteByTenantIdAndUserId(tenantId, userId);
        userRoleRepo.flush();
        for (String roleId : roleIds) {
            UserRoleEntity ur = new UserRoleEntity();
            ur.setUserId(userId); ur.setRoleId(roleId); ur.setTenantId(tenantId);
            ur.setAssignedAt(now);
            userRoleRepo.save(ur);
        }
    }

    private void validateRolesExist(List<String> roleIds, String tenantId) {
        if (roleIds == null) {
            return;
        }
        for (String roleId : roleIds) {
            if (roleRepo.findByIdAndTenantId(roleId, tenantId).isEmpty()) {
                throw new BusinessRuleException(ErrorCode.NOT_FOUND, "角色不存在：" + roleId);
            }
        }
    }

    /**
     * 密码复杂度校验（create 与个人中心改密共用）：
     * 长度 ≥8、非全同字符、至少含一个字母与一个数字。不满足抛 VALIDATION_FAILED。
     * 抽到 UserService 便于前后端规则统一，前端 profile/user-mgmt 可据此做一致的前置校验。
     */
    public static void validatePasswordComplexity(String password) {
        if (password == null || password.length() < 8) {
            throw new BusinessRuleException(ErrorCode.VALIDATION_FAILED, "密码长度至少 8 位");
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        char first = password.charAt(0);
        boolean allSame = true;
        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if (Character.isLetter(c)) hasLetter = true;
            if (Character.isDigit(c)) hasDigit = true;
            if (c != first) allSame = false;
        }
        if (allSame) {
            throw new BusinessRuleException(ErrorCode.VALIDATION_FAILED, "密码不能为完全相同字符");
        }
        if (!hasLetter || !hasDigit) {
            throw new BusinessRuleException(ErrorCode.VALIDATION_FAILED, "密码需同时包含字母与数字");
        }
    }

    private Map<String, List<String>> loadRolesByUser(String tenantId, Set<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<String, List<String>> map = new HashMap<>();
        for (UserRoleEntity ur : userRoleRepo.findByTenantIdAndUserIdIn(tenantId, userIds)) {
            map.computeIfAbsent(ur.getUserId(), k -> new ArrayList<>()).add(ur.getRoleId());
        }
        return map;
    }

    private UserEntity loadTenantUser(String id) {
        UserEntity e = userRepo.findById(id).orElseThrow(() -> new NotFoundException("用户不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private static boolean matchesKeyword(UserEntity e, String kw) {
        String k = kw.toLowerCase();
        return (e.getUsername() != null && e.getUsername().toLowerCase().contains(k))
                || (e.getRealName() != null && e.getRealName().toLowerCase().contains(k))
                || (e.getEmail() != null && e.getEmail().toLowerCase().contains(k));
    }

    private static UserApi.UserStats computeStats(List<UserEntity> all) {
        long total = all.size();
        long active = all.stream().filter(e -> "active".equalsIgnoreCase(e.getStatus())).count();
        long disabled = all.stream().filter(e -> "disabled".equalsIgnoreCase(e.getStatus())).count();
        long locked = all.stream().filter(e -> "locked".equalsIgnoreCase(e.getStatus())).count();
        long noMfa = all.stream().filter(e -> !e.isMfaEnabled()).count();
        return new UserApi.UserStats(total, active, disabled, locked, noMfa);
    }

    static SystemUser toDto(UserEntity e, List<String> roles) {
        return new SystemUser(
                e.getId(),
                e.getUsername(),
                e.getRealName(),
                e.getEmail(),
                e.getPhone(),
                roles == null ? List.of() : List.copyOf(roles),
                joinLabels(roles),
                e.getDepartment(),
                e.getStatus(),
                e.isMfaEnabled(),
                e.getLastLogin() == null ? null : e.getLastLogin().toString(),
                e.getCreatedAt() == null ? null : e.getCreatedAt().toString(),
                e.getLoginFailCount(),
                e.getRiskScore()
        );
    }

    static String joinLabels(List<String> roles) {
        if (roles == null || roles.isEmpty()) return "";
        return roles.stream().map(UserService::roleLabel).filter(s -> !s.isEmpty())
                .reduce((a, b) -> a + ", " + b).orElse("");
    }

    static String roleLabel(String role) {
        if (role == null) return "";
        return switch (role) {
            case "super_admin" -> "超级管理员";
            case "security_admin" -> "安全管理员";
            case "analyst" -> "安全分析师";
            case "auditor" -> "审计员";
            case "readonly" -> "只读用户";
            default -> role;
        };
    }

    private String currentOperator() {
        CurrentUser cu = CurrentUserHolder.get();
        return cu == null ? "system" : cu.username();
    }
}

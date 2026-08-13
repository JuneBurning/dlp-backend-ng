package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.platformmgmt.auth.api.RoleApi;
import com.dlp.platform.platformmgmt.auth.api.RoleApi.CreateRolePayload;
import com.dlp.platform.platformmgmt.auth.api.RoleApi.RoleDto;
import com.dlp.platform.platformmgmt.auth.repository.PermissionJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.RoleEntity;
import com.dlp.platform.platformmgmt.auth.repository.RoleJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.RolePermissionEntity;
import com.dlp.platform.platformmgmt.auth.repository.RolePermissionId;
import com.dlp.platform.platformmgmt.auth.repository.RolePermissionJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService.AuditFact;
import com.dlp.platform.platformmgmt.auth.web.CurrentUser;
import com.dlp.platform.platformmgmt.auth.web.CurrentUserHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * 角色管理服务（对接 /dlp/roles）。按 tenantId 隔离。
 * 标准 RBAC：角色-权限多对多，create 操作 platform_role_permissions，
 * permissions 为扁平权限码列表（如 ["dashboard:view","users:create"]）。
 */
@Service
public class RoleService {

    private final RoleJpaRepository roleRepo;
    private final RolePermissionJpaRepository rolePermRepo;
    private final PermissionJpaRepository permissionRepo;
    private final UserRoleJpaRepository userRoleRepo;
    private final AuditLogService auditLog;

    public RoleService(RoleJpaRepository roleRepo, RolePermissionJpaRepository rolePermRepo,
                       PermissionJpaRepository permissionRepo, UserRoleJpaRepository userRoleRepo,
                       AuditLogService auditLog) {
        this.roleRepo = roleRepo;
        this.rolePermRepo = rolePermRepo;
        this.permissionRepo = permissionRepo;
        this.userRoleRepo = userRoleRepo;
        this.auditLog = auditLog;
    }

    public RoleApi.RoleListResult list() {
        String tenantId = TenantContextHolder.requireTenantId();
        List<RoleEntity> roles = roleRepo.findByTenantId(tenantId);
        List<RoleDto> items = roles.stream().map(r -> toDto(r, tenantId)).toList();
        return new RoleApi.RoleListResult(items, items.size());
    }

    @Transactional
    public RoleDto create(CreateRolePayload payload, String ip, String userAgent) {
        String tenantId = TenantContextHolder.requireTenantId();
        if (roleRepo.findByIdAndTenantId(payload.id(), tenantId).isPresent()) {
            throw new BusinessRuleException(ErrorCode.DUPLICATE, "角色 ID 已存在：" + payload.id());
        }
        validatePermissionCodes(payload.permissions());
        RoleEntity e = new RoleEntity();
        e.setId(payload.id());
        e.setTenantId(tenantId);
        e.setName(payload.name());
        e.setDescription(payload.description());
        e.setBuiltIn(false);
        e.setForceMfa(payload.forceMfa());
        e.setCreatedAt(Instant.now());
        roleRepo.save(e);
        replaceRolePermissions(tenantId, payload.id(), payload.permissions());
        RoleDto dto = toDto(e, tenantId);
        auditLog.record(AuditFact.success(tenantId, currentOperator(), ip, userAgent, "create_role", payload.id(), null, dto));
        return dto;
    }

    private RoleDto toDto(RoleEntity e, String tenantId) {
        long userCount = userRoleRepo.countByTenantIdAndRoleId(tenantId, e.getId());
        List<String> perms = rolePermRepo.findByTenantIdAndRoleId(tenantId, e.getId()).stream()
                .map(p -> p.getPermissionCode()).toList();
        return new RoleDto(e.getId(), e.getName(), e.getDescription(), e.isBuiltIn(),
                userCount, e.isForceMfa(), perms);
    }

    private void replaceRolePermissions(String tenantId, String roleId, List<String> codes) {
        rolePermRepo.deleteByTenantIdAndRoleId(tenantId, roleId);
        rolePermRepo.flush();
        if (codes == null) {
            return;
        }
        for (String code : codes) {
            RolePermissionEntity rp = new RolePermissionEntity();
            rp.setRoleId(roleId); rp.setPermissionCode(code); rp.setTenantId(tenantId);
            rolePermRepo.save(rp);
        }
    }

    private void validatePermissionCodes(List<String> codes) {
        if (codes == null) {
            return;
        }
        for (String code : codes) {
            if (!permissionRepo.existsById(code)) {
                throw new BusinessRuleException(ErrorCode.VALIDATION_FAILED, "未知权限码：" + code);
            }
        }
    }

    private String currentOperator() {
        CurrentUser cu = CurrentUserHolder.get();
        return cu == null ? "system" : cu.username();
    }
}

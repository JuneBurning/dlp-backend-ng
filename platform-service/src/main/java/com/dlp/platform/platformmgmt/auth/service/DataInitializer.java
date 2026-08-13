package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleId;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService.AuditFact;
import com.dlp.platform.platformmgmt.config.PlatformProperties;
import com.dlp.platform.platformmgmt.config.PlatformProperties.Init;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 启动时幂等播种默认 admin 账号（BCrypt 哈希，避免硬编码哈希到 data.sql）+ 关联 super_admin 角色。
 * 账号/密码/租户/角色与是否启用均由 {@link Init}（dlp.platform.init.*）配置：
 * 默认 enabled=true、admin/admin123/t-default/super_admin，保留开发/测试便利；
 * 生产建议 dlp.platform.init.enabled=false 或覆盖 default-admin-password。
 * 5 个内置角色、41 权限码、47 角色-权限关联由 data.sql 播种。
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserJpaRepository userRepo;
    private final UserRoleJpaRepository userRoleRepo;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLog;
    private final Init init;

    public DataInitializer(UserJpaRepository userRepo, UserRoleJpaRepository userRoleRepo,
                           PasswordEncoder passwordEncoder, AuditLogService auditLog,
                           PlatformProperties props) {
        this.userRepo = userRepo;
        this.userRoleRepo = userRoleRepo;
        this.passwordEncoder = passwordEncoder;
        this.auditLog = auditLog;
        this.init = props.init();
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!init.enabled()) {
            log.info("默认管理员播种已关闭（dlp.platform.init.enabled=false），跳过");
            return;
        }
        if (userRepo.findByUsername(init.defaultAdminUsername()).isPresent()) {
            return;
        }
        String tenantId = init.defaultTenant();
        String roleId = init.superAdminRole();
        Instant now = Instant.now();
        UserEntity admin = new UserEntity();
        admin.setId("u-admin");
        admin.setTenantId(tenantId);
        admin.setUsername(init.defaultAdminUsername());
        admin.setPasswordHash(passwordEncoder.encode(init.defaultAdminPassword()));
        admin.setRealName("系统管理员");
        admin.setAvatar("");
        admin.setEmail("admin@dlp.local");
        admin.setPhone("");
        admin.setDepartment("平台运营");
        admin.setStatus("active");
        admin.setMfaEnabled(false);
        admin.setLoginFailCount(0);
        admin.setRiskScore(0);
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        userRepo.save(admin);

        // 标准 RBAC：关联 super_admin 角色（platform_user_roles）
        UserRoleId id = new UserRoleId("u-admin", roleId, tenantId);
        if (!userRoleRepo.existsById(id)) {
            UserRoleEntity ur = new UserRoleEntity();
            ur.setUserId("u-admin");
            ur.setRoleId(roleId);
            ur.setTenantId(tenantId);
            ur.setAssignedAt(now);
            userRoleRepo.save(ur);
        }

        auditLog.record(AuditFact.success(tenantId, "system", null, null, "system_init", init.defaultAdminUsername(), null, null));
        log.info("已播种默认管理员账号 {} / [configured]（租户 {}，角色 {}）",
                init.defaultAdminUsername(), tenantId, roleId);
    }
}

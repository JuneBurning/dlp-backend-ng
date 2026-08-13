package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleId;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService.AuditFact;
import com.dlp.platform.platformmgmt.config.PlatformProperties;
import com.dlp.platform.platformmgmt.config.PlatformProperties.Init;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * DataInitializer 单元测试（A1 环境守卫 + 可配置管理员）。覆盖：
 * init.enabled=false → 零调用；admin 已存在 → 跳过；不存在 → 创建 admin+关联 super_admin+审计；
 * 幂等（二跑无副作用）。
 */
@ExtendWith(MockitoExtension.class)
class DataInitializerTest {

    @Mock UserJpaRepository userRepo;
    @Mock UserRoleJpaRepository userRoleRepo;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AuditLogService auditLog;

    private DataInitializer service(Init init) {
        PlatformProperties props = new PlatformProperties(300, 5, 300, init);
        return new DataInitializer(userRepo, userRoleRepo, passwordEncoder, auditLog, props);
    }

    private Init init(boolean enabled, String username, String password) {
        return new Init(enabled, username, password, null, null);
    }

    @Test
    void run_disabled_skipsAllPersistence() {
        DataInitializer svc = service(init(false, "admin", "admin123"));
        svc.run(new DefaultApplicationArguments());
        verify(userRepo, never()).findByUsername(any());
        verify(userRepo, never()).save(any());
        verify(userRoleRepo, never()).save(any());
        verify(auditLog, never()).record(any());
    }

    @Test
    void run_enabledButAdminExists_skipsCreation() {
        when(userRepo.findByUsername("admin")).thenReturn(Optional.of(new UserEntity()));
        DataInitializer svc = service(init(true, "admin", "admin123"));
        svc.run(new DefaultApplicationArguments());
        verify(userRepo, never()).save(any());
        verify(userRoleRepo, never()).save(any());
        verify(auditLog, never()).record(any());
    }

    @Test
    void run_enabledAdminMissing_createsAdminWithSuperAdminRoleAndAudits() {
        when(userRepo.findByUsername("admin")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("admin123")).thenReturn("$2a$10$hashed");
        when(userRoleRepo.existsById(any())).thenReturn(false);

        DataInitializer svc = service(init(true, "admin", "admin123"));
        svc.run(new DefaultApplicationArguments());

        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepo).save(userCaptor.capture());
        UserEntity saved = userCaptor.getValue();
        assertThat(saved.getId()).isEqualTo("u-admin");
        assertThat(saved.getUsername()).isEqualTo("admin");
        assertThat(saved.getTenantId()).isEqualTo("t-default");
        assertThat(saved.getPasswordHash()).isEqualTo("$2a$10$hashed");
        assertThat(saved.getStatus()).isEqualTo("active");

        ArgumentCaptor<UserRoleId> idCaptor = ArgumentCaptor.forClass(UserRoleId.class);
        verify(userRoleRepo).existsById(idCaptor.capture());
        assertThat(idCaptor.getValue().getRoleId()).isEqualTo("super_admin");
        verify(userRoleRepo).save(any());

        ArgumentCaptor<AuditFact> factCaptor = ArgumentCaptor.forClass(AuditFact.class);
        verify(auditLog).record(factCaptor.capture());
        assertThat(factCaptor.getValue().operationType()).isEqualTo("system_init");
        assertThat(factCaptor.getValue().result()).isEqualTo("success");
    }

    @Test
    void run_configuredCredentialsApplied() {
        when(userRepo.findByUsername("ops")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("S3cret@2026")).thenReturn("$2a$10$hashed2");
        when(userRoleRepo.existsById(any())).thenReturn(true); // 角色已存在，不重复 save

        DataInitializer svc = service(new Init(true, "ops", "S3cret@2026", "t-acme", "security_admin"));
        svc.run(new DefaultApplicationArguments());

        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepo).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getUsername()).isEqualTo("ops");
        assertThat(userCaptor.getValue().getTenantId()).isEqualTo("t-acme");
        ArgumentCaptor<UserRoleId> idCaptor = ArgumentCaptor.forClass(UserRoleId.class);
        verify(userRoleRepo).existsById(idCaptor.capture());
        assertThat(idCaptor.getValue().getRoleId()).isEqualTo("security_admin");
        // 角色已存在 → 不重复 save
        verify(userRoleRepo, never()).save(any());
    }

    @Test
    void run_idempotent_secondRunNoSideEffects() {
        when(userRepo.findByUsername("admin")).thenReturn(Optional.of(new UserEntity()));
        DataInitializer svc = service(init(true, "admin", "admin123"));
        svc.run(new DefaultApplicationArguments());
        svc.run(new DefaultApplicationArguments());
        verify(userRepo, times(2)).findByUsername("admin");
        verify(userRepo, never()).save(any());
    }
}

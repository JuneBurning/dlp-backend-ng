package com.dlp.platform.common.tenant;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.api.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 多租户隔离横切能力单元测试（Req 13.2/13.5）。
 * - 越权访问拦截 + 安全审计告警（Task 20.1）
 * - 数据实体缺失 tenantId 写入拒绝（Task 20.2）
 */
class TenantGuardCrossCuttingTest {

    private final InMemorySecurityAuditAlerter alerter = new InMemorySecurityAuditAlerter();
    private final TenantGuard guard = new TenantGuard(alerter);

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext("t1", UUID.randomUUID().toString()));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
        alerter.clear();
    }

    @Test
    void crossTenantAccessDenied_generatesAuditAlert() {
        assertThatThrownBy(() -> guard.requireTenantMatch("t2"))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
        assertThat(alerter.count()).isEqualTo(1);
    }

    @Test
    void writeWithMissingTenantId_rejected() {
        assertThatThrownBy(() -> guard.ensureTenantIdPresent(null))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.TENANT_ID_MISSING);
        assertThatThrownBy(() -> guard.ensureTenantIdPresent("  "))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void sameTenantAccess_allowed() {
        guard.requireTenantMatch("t1");
        assertThat(alerter.count()).isZero();
    }
}

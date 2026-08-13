package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.platformmgmt.auth.api.TenantApi.CreateTenantPayload;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 租户管理测试（迁移自旧 PlatformServiceTest.createTenant 用例）。
 */
@SpringBootTest
@Transactional
class TenantMgmtServiceTest {

    @Autowired
    TenantMgmtService tenantMgmtService;

    @Test
    void createTenant_happy() {
        var t = tenantMgmtService.create(new CreateTenantPayload("Acme-" + System.nanoTime(), null, "active", "logical", "enterprise", null, 90), null, null);
        assertThat(t.name()).startsWith("Acme-");
    }

    @Test
    void createTenant_duplicateName_rejected() {
        String name = "Dup-" + System.nanoTime();
        tenantMgmtService.create(new CreateTenantPayload(name, null, "active", "logical", "enterprise", null, 90), null, null);
        assertThatThrownBy(() -> tenantMgmtService.create(new CreateTenantPayload(name, null, "active", "logical", "enterprise", null, 90), null, null))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.DUPLICATE);
    }

    @Test
    void createTenant_invalidRetention_rejected() {
        assertThatThrownBy(() -> tenantMgmtService.create(new CreateTenantPayload("Bad-" + System.nanoTime(), null, "active", "logical", "enterprise", null, 99999), null, null))
                .isInstanceOf(ValidationException.class);
    }
}

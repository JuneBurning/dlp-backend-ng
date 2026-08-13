package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.platformmgmt.auth.api.AuditLogApi.AuditLogListResult;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService.AuditFact;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 审计日志服务测试（迁移自旧 PlatformServiceTest.getAuditLog 用例）。
 */
@SpringBootTest
@Transactional
class AuditLogServiceTest {

    @Autowired
    AuditLogService auditLogService;

    @BeforeEach
    void setup() {
        // 用唯一测试租户，避免与 DataInitializer 的 t-default 审计记录串扰
        TenantContextHolder.set(new TenantContext("t-audit-test", "test-req"));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @Test
    void getAuditLog_empty_totalZero() {
        AuditLogListResult page = auditLogService.list(1, 20, null, null, null, null, null, null);
        assertThat(page.items()).isEmpty();
        assertThat(page.total()).isZero();
    }

    @Test
    void getAuditLog_happy_filteredByOperator() {
        auditLogService.record(AuditFact.success("t-audit-test", "alice", null, null, "create", "x", null, null));
        auditLogService.record(AuditFact.success("t-audit-test", "bob", null, null, "delete", "y", null, null));
        AuditLogListResult page = auditLogService.list(1, 20, null, null, "alice", null, null, null);
        assertThat(page.total()).isEqualTo(1);
    }
}

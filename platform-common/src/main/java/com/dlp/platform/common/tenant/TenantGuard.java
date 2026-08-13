package com.dlp.platform.common.tenant;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.api.ErrorCode;

import java.util.UUID;

/**
 * 租户守卫。数据访问层强制注入 tenantId 谓词，拦截越权访问并生成安全审计告警（Req 13.1/13.2/13.5）。
 * 由 PlatformCommonAutoConfiguration 作为 @Bean 注册。
 */
public class TenantGuard {

    private final SecurityAuditAlerter alerter;

    public TenantGuard(SecurityAuditAlerter alerter) {
        this.alerter = alerter;
    }

    /** 当前上下文租户 ID。 */
    public String currentTenantId() {
        return TenantContextHolder.requireTenantId();
    }

    /** 当前上下文（含 requestId）。 */
    public TenantContext currentContext() {
        return TenantContextHolder.require();
    }

    /**
     * 校验某条记录的 tenantId 与当前上下文匹配；不匹配时拒绝并生成越权告警（Req 13.2）。
     */
    public void requireTenantMatch(String recordTenantId) {
        TenantContext ctx = TenantContextHolder.require();
        String current = ctx.getTenantId();
        if (recordTenantId == null || !current.equals(recordTenantId)) {
            String target = recordTenantId == null ? "<null>" : recordTenantId;
            alerter.alertCrossTenantAccess(current, target, ctx.getRequestId(),
                    "越权访问：上下文租户与目标记录租户不匹配");
            throw new CrossTenantAccessDeniedException(current, target, ctx.getRequestId());
        }
    }

    /**
     * 写入/发布前校验数据实体携带非空 tenantId（Req 13.5）。
     */
    public String ensureTenantIdPresent(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new ValidationException(ErrorCode.TENANT_ID_MISSING, "数据实体缺失 tenantId");
        }
        return tenantId;
    }

    /** 生成请求标识（无上下文时使用）。 */
    public String newRequestId() {
        return UUID.randomUUID().toString();
    }
}

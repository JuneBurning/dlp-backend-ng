package com.dlp.platform.platformmgmt.auth.api;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/**
 * 租户管理 DTO（对接 apps/web-antd/src/api/dlp/platform.ts 租户部分）。
 */
public final class TenantApi {

    private TenantApi() {
    }

    public record TenantNodeDto(
            String id,
            String name,
            String parentId,
            String status,
            String isolationMode,
            String plan,
            String adminContact,
            int orgUnitCount,
            int adminSeatCount,
            int protectedEntityCount,
            String createdAt,
            List<TenantNodeDto> children
    ) {
        public TenantNodeDto {
            children = children == null ? List.of() : List.copyOf(children);
        }
    }

    public record TenantStats(
            long totalTenants,
            long activeTenants,
            long trialTenants,
            long suspendedTenants,
            long totalProtectedEntities
    ) {
    }

    public record TenantListResponse(List<TenantNodeDto> items, TenantStats stats, long total) {
    }

    public record CreateTenantPayload(
            @NotBlank String name,
            String parentId,
            String status,
            String isolationMode,
            String plan,
            String adminContact,
            Integer dataRetentionDays
    ) {
    }

    public record UpdateTenantPayload(
            String name,
            String status,
            String isolationMode,
            String plan,
            String adminContact
    ) {
    }

    public record TenantDeleteResult(boolean deleted, String id) {
    }
}

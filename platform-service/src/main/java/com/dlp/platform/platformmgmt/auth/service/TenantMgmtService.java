package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.platformmgmt.auth.api.TenantApi.CreateTenantPayload;
import com.dlp.platform.platformmgmt.auth.api.TenantApi.TenantDeleteResult;
import com.dlp.platform.platformmgmt.auth.api.TenantApi.TenantListResponse;
import com.dlp.platform.platformmgmt.auth.api.TenantApi.TenantNodeDto;
import com.dlp.platform.platformmgmt.auth.api.TenantApi.TenantStats;
import com.dlp.platform.platformmgmt.auth.api.TenantApi.UpdateTenantPayload;
import com.dlp.platform.platformmgmt.auth.repository.TenantEntity;
import com.dlp.platform.platformmgmt.auth.repository.TenantJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService.AuditFact;
import com.dlp.platform.platformmgmt.auth.web.CurrentUser;
import com.dlp.platform.platformmgmt.auth.web.CurrentUserHolder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 租户管理服务（对接 /dlp/platform/tenants）。平台级操作，不按 tenantId 隔离（跨租户树）。
 */
@Service
public class TenantMgmtService {

    private static final String ROOT_KEY = "<root>";

    private final TenantJpaRepository tenantRepo;
    private final AuditLogService auditLog;

    public TenantMgmtService(TenantJpaRepository tenantRepo, AuditLogService auditLog) {
        this.tenantRepo = tenantRepo;
        this.auditLog = auditLog;
    }

    public TenantListResponse list() {
        List<TenantEntity> all = tenantRepo.findAll();
        Map<String, List<TenantEntity>> byParent = new HashMap<>();
        for (TenantEntity e : all) {
            String key = e.getParentId() == null ? ROOT_KEY : e.getParentId();
            byParent.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(e);
        }
        List<TenantNodeDto> tree = buildChildren(byParent, ROOT_KEY);
        long total = all.size();
        long active = all.stream().filter(e -> "active".equalsIgnoreCase(e.getStatus())).count();
        long trial = all.stream().filter(e -> "trial".equalsIgnoreCase(e.getStatus())).count();
        long suspended = all.stream().filter(e -> "suspended".equalsIgnoreCase(e.getStatus())).count();
        long protectedEntities = all.stream().mapToInt(TenantEntity::getProtectedEntityCount).sum();
        TenantStats stats = new TenantStats(total, active, trial, suspended, protectedEntities);
        return new TenantListResponse(tree, stats, total);
    }

    public TenantNodeDto create(CreateTenantPayload p, String ip, String userAgent) {
        if (p.name() == null || p.name().isBlank()) {
            throw new BusinessRuleException(ErrorCode.MISSING_PARAMETER, "租户名称不能为空");
        }
        if (tenantRepo.existsByName(p.name())) {
            throw new BusinessRuleException(ErrorCode.DUPLICATE, "租户名称已存在：" + p.name());
        }
        if (p.parentId() != null && !p.parentId().isBlank() && tenantRepo.findById(p.parentId()).isEmpty()) {
            throw new BusinessRuleException(ErrorCode.NOT_FOUND, "父租户不存在：" + p.parentId());
        }
        int retentionDays = p.dataRetentionDays() == null ? 90 : p.dataRetentionDays();
        if (retentionDays < 1 || retentionDays > 3650) {
            throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE, "数据保留天数超出范围（1-3650）");
        }
        Instant now = Instant.now();
        TenantEntity e = new TenantEntity();
        e.setId(UUID.randomUUID().toString());
        e.setName(p.name());
        e.setParentId(p.parentId());
        e.setStatus(p.status() == null ? "active" : p.status());
        e.setIsolationMode(p.isolationMode() == null ? "logical" : p.isolationMode());
        e.setPlan(p.plan() == null ? "enterprise" : p.plan());
        e.setAdminContact(p.adminContact());
        e.setDataRetentionDays(retentionDays);
        e.setHotTierDays(7);
        e.setWarmTierDays(30);
        e.setOrgUnitCount(0);
        e.setAdminSeatCount(0);
        e.setProtectedEntityCount(0);
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        tenantRepo.save(e);
        auditLog.record(AuditFact.success(currentTenant(), currentOperator(), ip, userAgent, "create_tenant", e.getId(), null, toDto(e)));
        return toDto(e);
    }

    public TenantNodeDto update(String id, UpdateTenantPayload p, String ip, String userAgent) {
        TenantEntity e = tenantRepo.findById(id).orElseThrow(() -> new NotFoundException("租户不存在：" + id));
        TenantNodeDto before = toDto(e);
        if (p.name() != null) e.setName(p.name());
        if (p.status() != null) e.setStatus(p.status());
        if (p.isolationMode() != null) e.setIsolationMode(p.isolationMode());
        if (p.plan() != null) e.setPlan(p.plan());
        if (p.adminContact() != null) e.setAdminContact(p.adminContact());
        e.setUpdatedAt(Instant.now());
        tenantRepo.save(e);
        auditLog.record(AuditFact.success(currentTenant(), currentOperator(), ip, userAgent, "update_tenant", e.getId(), before, toDto(e)));
        return toDto(e);
    }

    public TenantDeleteResult delete(String id, String ip, String userAgent) {
        TenantEntity e = tenantRepo.findById(id).orElseThrow(() -> new NotFoundException("租户不存在：" + id));
        if (!tenantRepo.findByParentId(id).isEmpty()) {
            throw new BusinessRuleException(ErrorCode.BUSINESS_RULE_VIOLATED, "请先删除子租户");
        }
        TenantNodeDto before = toDto(e);
        tenantRepo.delete(e);
        auditLog.record(AuditFact.success(currentTenant(), currentOperator(), ip, userAgent, "delete_tenant", e.getId(), before, null));
        return new TenantDeleteResult(true, id);
    }

    private List<TenantNodeDto> buildChildren(Map<String, List<TenantEntity>> byParent, String parentKey) {
        return byParent.getOrDefault(parentKey, List.of()).stream()
                .map(e -> new TenantNodeDto(
                        e.getId(),
                        e.getName(),
                        e.getParentId(),
                        e.getStatus(),
                        e.getIsolationMode(),
                        e.getPlan(),
                        e.getAdminContact(),
                        e.getOrgUnitCount(),
                        e.getAdminSeatCount(),
                        e.getProtectedEntityCount(),
                        e.getCreatedAt() == null ? null : e.getCreatedAt().toString(),
                        buildChildren(byParent, e.getId())
                ))
                .toList();
    }

    private static TenantNodeDto toDto(TenantEntity e) {
        return new TenantNodeDto(e.getId(), e.getName(), e.getParentId(), e.getStatus(), e.getIsolationMode(),
                e.getPlan(), e.getAdminContact(), e.getOrgUnitCount(), e.getAdminSeatCount(),
                e.getProtectedEntityCount(), e.getCreatedAt() == null ? null : e.getCreatedAt().toString(), List.of());
    }

    private String currentOperator() {
        CurrentUser cu = CurrentUserHolder.get();
        return cu == null ? "system" : cu.username();
    }

    private String currentTenant() {
        CurrentUser cu = CurrentUserHolder.get();
        return cu == null ? "system" : cu.tenantId();
    }
}

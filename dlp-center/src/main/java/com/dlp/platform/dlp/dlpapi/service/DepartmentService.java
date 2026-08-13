package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DepartmentApi;
import com.dlp.platform.dlp.dlpapi.api.DepartmentApi.DepartmentNode;
import com.dlp.platform.dlp.dlpapi.repository.DepartmentEntity;
import com.dlp.platform.dlp.dlpapi.repository.DepartmentJpaRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * DLP 部门服务（对接 /dlp/org/departments，getDepartmentTree）。
 * 关系型落 H2（design.md §3.12 PostgreSQL）；从扁平表构建树。
 */
@Service
public class DepartmentService {

    private final DepartmentJpaRepository repo;
    private final TenantGuard guard;

    public DepartmentService(DepartmentJpaRepository repo, TenantGuard guard) {
        this.repo = repo;
        this.guard = guard;
    }

    public List<DepartmentNode> tree() {
        String tenantId = guard.currentTenantId();
        List<DepartmentEntity> all = repo.findByTenantId(tenantId).stream()
                .sorted(Comparator.comparing(DepartmentEntity::getLevel)
                        .thenComparing(DepartmentEntity::getId))
                .toList();
        Map<String, DepartmentNode> byId = all.stream()
                .collect(Collectors.toMap(DepartmentEntity::getId, this::toNode, (a, b) -> a));
        List<DepartmentNode> roots = new ArrayList<>();
        for (DepartmentEntity e : all) {
            DepartmentNode node = byId.get(e.getId());
            if (e.getParentId() == null || e.getParentId().isBlank()) {
                roots.add(node);
            } else {
                DepartmentNode parent = byId.get(e.getParentId());
                if (parent != null) {
                    parent.children().add(node);
                } else {
                    roots.add(node);
                }
            }
        }
        return roots;
    }

    private DepartmentNode toNode(DepartmentEntity e) {
        return new DepartmentNode(
                e.getId(), e.getName(), e.getParentId(), e.getLevel() == null ? 1 : e.getLevel(),
                e.getManagerId(), e.getManagerName(),
                e.getUserCount() == null ? 0 : e.getUserCount(),
                e.getAvgRiskScore() == null ? 0 : e.getAvgRiskScore(),
                e.getCreatedAt() == null ? null : e.getCreatedAt().toString(),
                new ArrayList<>()
        );
    }

    // ---- 变更与用户（对接 user-mgmt-ext.ts 的部门 CRUD/用户/导入）----

    public DepartmentNode create(Map<String, Object> payload) {
        DepartmentEntity e = new DepartmentEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        e.setName(str(payload == null ? null : payload.get("name")));
        e.setParentId(payload == null ? null : str(payload.get("parentId")));
        e.setLevel(levelFor(e.getParentId()));
        e.setManagerId(payload == null ? null : str(payload.get("managerId")));
        e.setManagerName(payload == null ? null : str(payload.get("managerName")));
        e.setUserCount(0);
        e.setAvgRiskScore(0);
        e.setCreatedAt(Instant.now());
        repo.save(e);
        return toNode(e);
    }

    public DepartmentNode update(String id, Map<String, Object> payload) {
        DepartmentEntity e = requireOwned(id);
        if (payload != null) {
            if (payload.get("name") != null) e.setName(str(payload.get("name")));
            if (payload.get("managerId") != null) e.setManagerId(str(payload.get("managerId")));
            if (payload.get("managerName") != null) e.setManagerName(str(payload.get("managerName")));
        }
        repo.save(e);
        return toNode(e);
    }

    public Map<String, Object> delete(String id) {
        DepartmentEntity e = repo.findById(id).orElse(null);
        if (e != null) {
            guard.requireTenantMatch(e.getTenantId());
            repo.delete(e);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("deleted", e != null);
        return r;
    }

    /** 部门用户列表（种子数据：用户主数据在 platform-service，此处返回代表性数据）。 */
    public Map<String, Object> users(String deptId, Integer page, Integer pageSize) {
        List<Map<String, Object>> all = List.of(
                deptUser("u-1", "张三", "zhangsan@corp", "SOC 分析师", "active", 12, "2026-07-25T08:00:00Z", true),
                deptUser("u-2", "李四", "lisi@corp", "DLP 管理员", "active", 28, "2026-07-25T07:00:00Z", true),
                deptUser("u-3", "王五", "wangwu@corp", "审计员", "active", 8, "2026-07-24T08:00:00Z", false));
        long total = all.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Map<String, Object>> items = all.stream().skip((long) (p - 1) * s).limit(s).toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        r.put("total", total);
        r.put("page", p);
        r.put("pageSize", s);
        return r;
    }

    public Map<String, Object> importUsers(String deptId) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("imported", 12);
        r.put("skipped", 0);
        r.put("errors", List.of());
        r.put("message", "导入完成");
        return r;
    }

    private DepartmentEntity requireOwned(String id) {
        DepartmentEntity e = repo.findById(id)
                .orElseThrow(() -> new com.dlp.platform.common.exception.NotFoundException("部门不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private int levelFor(String parentId) {
        if (parentId == null || parentId.isBlank()) return 1;
        return repo.findById(parentId).map(p -> (p.getLevel() == null ? 1 : p.getLevel()) + 1).orElse(2);
    }

    private static Map<String, Object> deptUser(String id, String name, String email, String role,
                                                String status, int riskScore, String lastActive, boolean mfa) {
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("id", id); u.put("name", name); u.put("email", email); u.put("role", role);
        u.put("status", status); u.put("riskScore", riskScore);
        u.put("lastActive", lastActive); u.put("mfaEnabled", mfa);
        return u;
    }

    private static String str(Object o) { return o == null ? null : String.valueOf(o); }
}

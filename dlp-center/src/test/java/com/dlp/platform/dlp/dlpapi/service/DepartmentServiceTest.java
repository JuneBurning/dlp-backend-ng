package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DepartmentApi.DepartmentNode;
import com.dlp.platform.dlp.dlpapi.repository.DepartmentEntity;
import com.dlp.platform.dlp.dlpapi.repository.DepartmentJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 部门服务单元测试（树构建 + CRUD + 用户分页）。
 */
@ExtendWith(MockitoExtension.class)
class DepartmentServiceTest {

    private static final String TENANT = "t-dept";

    @Mock
    private DepartmentJpaRepository repo;

    private TenantGuard guard;
    private DepartmentService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new DepartmentService(repo, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private DepartmentEntity entity(String id, String name, String parentId, int level) {
        DepartmentEntity e = new DepartmentEntity();
        e.setId(id);
        e.setTenantId(TENANT);
        e.setName(name);
        e.setParentId(parentId);
        e.setLevel(level);
        e.setManagerId("m-1");
        e.setManagerName("管理者");
        e.setUserCount(10);
        e.setAvgRiskScore(30);
        e.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
        return e;
    }

    @Test
    void tree_buildsHierarchyWithOrphanAsRoot() {
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(
                entity("d-1", "根", null, 1),
                entity("d-2", "子", "d-1", 2),
                entity("d-3", "孤儿", "ghost", 2)));

        List<DepartmentNode> roots = service.tree();

        assertThat(roots).hasSize(2);
        assertThat(roots.get(0).id()).isEqualTo("d-1");
        assertThat(roots.get(0).children()).hasSize(1);
        assertThat(roots.get(0).children().get(0).id()).isEqualTo("d-2");
        assertThat(roots.get(1).id()).isEqualTo("d-3");
    }

    @Test
    void tree_empty_returnsEmpty() {
        when(repo.findByTenantId(TENANT)).thenReturn(List.of());

        List<DepartmentNode> roots = service.tree();
        assertThat(roots).isEmpty();
    }

    @Test
    void create_noParent_level1() {
        DepartmentNode node = service.create(Map.of("name", "新部门"));

        assertThat(node.name()).isEqualTo("新部门");
        assertThat(node.level()).isEqualTo(1);
        assertThat(node.userCount()).isZero();
        verify(repo).save(any(DepartmentEntity.class));
    }

    @Test
    void create_withParent_inheritsLevel() {
        when(repo.findById("p-1")).thenReturn(Optional.of(entity("p-1", "父", null, 2)));

        DepartmentNode node = service.create(Map.of("name", "子部门", "parentId", "p-1"));

        assertThat(node.level()).isEqualTo(3);
        verify(repo).save(any(DepartmentEntity.class));
    }

    @Test
    void update_happy_updatesName() {
        when(repo.findById("d-1")).thenReturn(Optional.of(entity("d-1", "旧名", null, 1)));

        DepartmentNode node = service.update("d-1", Map.of("name", "新名"));

        assertThat(node.name()).isEqualTo("新名");
        verify(repo).save(any(DepartmentEntity.class));
    }

    @Test
    void update_notFound_rejected() {
        when(repo.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update("missing", Map.of("name", "x")))
                .isInstanceOf(NotFoundException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void update_crossTenant_rejected() {
        DepartmentEntity other = entity("d-1", "名", null, 1);
        other.setTenantId("other-tenant");
        when(repo.findById("d-1")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.update("d-1", Map.of("name", "x")))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void delete_existingOwned_deletes() {
        when(repo.findById("d-1")).thenReturn(Optional.of(entity("d-1", "根", null, 1)));

        Map<String, Object> r = service.delete("d-1");

        assertThat(r.get("id")).isEqualTo("d-1");
        assertThat(r.get("deleted")).isEqualTo(true);
        verify(repo).delete(any(DepartmentEntity.class));
    }

    @Test
    void delete_notFound_returnsDeletedFalse() {
        when(repo.findById("missing")).thenReturn(Optional.empty());

        Map<String, Object> r = service.delete("missing");

        assertThat(r.get("deleted")).isEqualTo(false);
        verify(repo, never()).delete(any());
    }

    @Test
    void users_pagination_firstPage() {
        Map<String, Object> r = service.users("d-1", 1, 2);
        assertThat(((List<?>) r.get("items"))).hasSize(2);
        assertThat(r.get("total")).isEqualTo(3L);
        assertThat(r.get("page")).isEqualTo(1);
        assertThat(r.get("pageSize")).isEqualTo(2);
    }

    @Test
    void users_pagination_secondPage_returnsRemaining() {
        Map<String, Object> r = service.users("d-1", 2, 2);
        assertThat(((List<?>) r.get("items"))).hasSize(1);
        assertThat(r.get("total")).isEqualTo(3L);
    }

    @Test
    void importUsers_returnsStaticResult() {
        Map<String, Object> r = service.importUsers("d-1");
        assertThat(r.get("imported")).isEqualTo(12);
        assertThat(r.get("skipped")).isEqualTo(0);
        assertThat((List<?>) r.get("errors")).isEmpty();
    }
}

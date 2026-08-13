package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.CategoryListResult;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.CategoryNode;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.ClassificationLabel;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.CreateCategoryPayload;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.CreateLabelPayload;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.LabelStats;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.UpdateCategoryPayload;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.UpdateLabelPayload;
import com.dlp.platform.dlp.dlpapi.repository.ClassificationCategoryEntity;
import com.dlp.platform.dlp.dlpapi.repository.ClassificationCategoryJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.ClassificationLabelEntity;
import com.dlp.platform.dlp.dlpapi.repository.ClassificationLabelJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DLP 数据分类服务单元测试（分类树/标签 CRUD/绑定/统计/tenant isolation）。
 * 纯单元：mock JPA 仓储；真 TenantGuard + ObjectMapper。
 */
@ExtendWith(MockitoExtension.class)
class ClassificationServiceTest {

    private static final String TENANT = "t-cls";

    @Mock
    private ClassificationCategoryJpaRepository catRepo;
    @Mock
    private ClassificationLabelJpaRepository labelRepo;

    private TenantGuard guard;
    private ClassificationService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new ClassificationService(catRepo, labelRepo, guard, new ObjectMapper());
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    // ---- categoryTree ----

    @Test
    void categoryTree_buildsHierarchy() {
        ClassificationCategoryEntity root = cat("c-1", TENANT, "财务", null, 1);
        ClassificationCategoryEntity child = cat("c-2", TENANT, "薪酬", "c-1", 2);
        when(catRepo.findByTenantId(TENANT)).thenReturn(List.of(root, child));

        CategoryListResult result = service.categoryTree();

        assertThat(result.total()).isEqualTo(2);
        assertThat(result.items()).hasSize(1);
        CategoryNode rootNode = result.items().get(0);
        assertThat(rootNode.id()).isEqualTo("c-1");
        assertThat(rootNode.children()).hasSize(1);
        assertThat(rootNode.children().get(0).id()).isEqualTo("c-2");
    }

    @Test
    void categoryTree_orphanChild_becomesRoot() {
        ClassificationCategoryEntity orphan = cat("c-2", TENANT, "薪酬", "c-missing", 2);
        when(catRepo.findByTenantId(TENANT)).thenReturn(List.of(orphan));

        CategoryListResult result = service.categoryTree();

        // 父不存在 → 作为根返回
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).id()).isEqualTo("c-2");
    }

    @Test
    void categoryTree_empty_returnsEmptyRoots() {
        when(catRepo.findByTenantId(TENANT)).thenReturn(List.of());

        CategoryListResult result = service.categoryTree();

        assertThat(result.total()).isZero();
        assertThat(result.items()).isEmpty();
    }

    // ---- createCategory ----

    @Test
    void createCategory_nullName_rejected() {
        assertThatThrownBy(() -> service.createCategory(new CreateCategoryPayload(null, null, null)))
                .isInstanceOf(ValidationException.class);
        verify(catRepo, never()).save(any());
    }

    @Test
    void createCategory_happy_rootDefaultsLevel1() {
        CategoryNode result = service.createCategory(new CreateCategoryPayload("财务", null, null));

        assertThat(result.name()).isEqualTo("财务");
        assertThat(result.level()).isEqualTo(1);
        assertThat(result.color()).isEqualTo("#7c5cff");
        verify(catRepo).save(any(ClassificationCategoryEntity.class));
    }

    @Test
    void createCategory_withParent_setsLevel2() {
        CategoryNode result = service.createCategory(
                new CreateCategoryPayload("薪酬", "c-1", "#ff0000"));

        assertThat(result.level()).isEqualTo(2);
        assertThat(result.parentId()).isEqualTo("c-1");
        assertThat(result.color()).isEqualTo("#ff0000");
    }

    // ---- updateCategory ----

    @Test
    void updateCategory_notFound_rejected() {
        when(catRepo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateCategory("missing",
                new UpdateCategoryPayload(null, null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void updateCategory_tenantMismatch_rejected() {
        when(catRepo.findById("c-1")).thenReturn(Optional.of(cat("c-1", "other", "x", null, 1)));
        assertThatThrownBy(() -> service.updateCategory("c-1",
                new UpdateCategoryPayload("新名", null, null)))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void updateCategory_happy() {
        when(catRepo.findById("c-1")).thenReturn(Optional.of(cat("c-1", TENANT, "旧名", null, 1)));

        var r = service.updateCategory("c-1", new UpdateCategoryPayload("新名", "#00ff00", null));

        assertThat(r.get("success")).isEqualTo(true);
        verify(catRepo).save(any(ClassificationCategoryEntity.class));
    }

    // ---- deleteCategory ----

    @Test
    void deleteCategory_notFound_rejected() {
        when(catRepo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteCategory("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void deleteCategory_happy() {
        when(catRepo.findById("c-1")).thenReturn(Optional.of(cat("c-1", TENANT, "x", null, 1)));
        var r = service.deleteCategory("c-1");
        assertThat(r.get("success")).isEqualTo(true);
        verify(catRepo).delete(any(ClassificationCategoryEntity.class));
    }

    // ---- labels ----

    @Test
    void labels_filtersByCategorySensitivityKeyword() {
        ClassificationLabelEntity a = label("l-1", TENANT, "身份证号", "c-1", "critical");
        ClassificationLabelEntity b = label("l-2", TENANT, "手机号", "c-2", "high");
        when(labelRepo.findByTenantId(TENANT)).thenReturn(List.of(a, b));

        var r = service.labels("c-1", null, null);
        assertThat(r.total()).isEqualTo(1);
        assertThat(r.items().get(0).name()).isEqualTo("身份证号");

        var r2 = service.labels(null, "critical", null);
        assertThat(r2.total()).isEqualTo(1);

        var r3 = service.labels(null, null, "手机");
        assertThat(r3.total()).isEqualTo(1);
    }

    // ---- createLabel ----

    @Test
    void createLabel_nullName_rejected() {
        assertThatThrownBy(() -> service.createLabel(
                new CreateLabelPayload(null, "c-1", null, null, null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void createLabel_nullCategoryId_rejected() {
        assertThatThrownBy(() -> service.createLabel(
                new CreateLabelPayload("身份证号", null, null, null, null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void createLabel_happy_defaultsSensitivity() {
        ClassificationLabel result = service.createLabel(
                new CreateLabelPayload("身份证号", "c-1", null, null, List.of("dr-1")));

        assertThat(result.name()).isEqualTo("身份证号");
        assertThat(result.sensitivity()).isEqualTo("medium");
        assertThat(result.color()).isEqualTo("#7c5cff");
        assertThat(result.ruleIds()).containsExactly("dr-1");
        verify(labelRepo).save(any(ClassificationLabelEntity.class));
    }

    @Test
    void createLabel_customSensitivityAndColor() {
        ClassificationLabel result = service.createLabel(
                new CreateLabelPayload("身份证号", "c-1", "critical", "#ff0000", null));

        assertThat(result.sensitivity()).isEqualTo("critical");
        assertThat(result.color()).isEqualTo("#ff0000");
        assertThat(result.ruleIds()).isEmpty();
    }

    // ---- updateLabel ----

    @Test
    void updateLabel_notFound_rejected() {
        when(labelRepo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateLabel("missing",
                new UpdateLabelPayload(null, null, null, null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void updateLabel_tenantMismatch_rejected() {
        when(labelRepo.findById("l-1")).thenReturn(Optional.of(label("l-1", "other", "x", "c-1", "high")));
        assertThatThrownBy(() -> service.updateLabel("l-1",
                new UpdateLabelPayload("新名", null, null, null, null)))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void updateLabel_happy() {
        when(labelRepo.findById("l-1")).thenReturn(Optional.of(label("l-1", TENANT, "旧名", "c-1", "high")));

        var r = service.updateLabel("l-1", new UpdateLabelPayload(
                "新名", null, "critical", null, List.of("dr-2")));

        assertThat(r.get("success")).isEqualTo(true);
        verify(labelRepo).save(any(ClassificationLabelEntity.class));
    }

    // ---- deleteLabel ----

    @Test
    void deleteLabel_notFound_rejected() {
        when(labelRepo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteLabel("missing")).isInstanceOf(NotFoundException.class);
    }

    // ---- bindRules ----

    @Test
    void bindRules_happy() {
        when(labelRepo.findById("l-1")).thenReturn(Optional.of(label("l-1", TENANT, "身份证号", "c-1", "high")));

        var r = service.bindRules("l-1", List.of("dr-1", "dr-2"));

        assertThat(r.success()).isTrue();
        assertThat(r.labelId()).isEqualTo("l-1");
        assertThat(r.ruleIds()).containsExactly("dr-1", "dr-2");
        verify(labelRepo).save(any(ClassificationLabelEntity.class));
    }

    @Test
    void bindRules_nullRuleIds_usesEmptyList() {
        when(labelRepo.findById("l-1")).thenReturn(Optional.of(label("l-1", TENANT, "x", "c-1", "high")));

        var r = service.bindRules("l-1", null);

        assertThat(r.success()).isTrue();
        assertThat(r.ruleIds()).isEmpty();
    }

    // ---- preview ----

    @Test
    void preview_happy_returnsStaticPreview() {
        var result = service.preview(List.of("dr-1", "dr-2"));

        assertThat(result.sensitivity()).isEqualTo("critical");
        assertThat(result.matchedRules()).hasSize(2);
    }

    // ---- stats ----

    @Test
    void stats_happy_aggregates() {
        when(catRepo.findByTenantId(TENANT)).thenReturn(List.of(cat("c-1", TENANT, "财务", null, 1)));
        ClassificationLabelEntity l1 = label("l-1", TENANT, "身份证号", "c-1", "critical");
        l1.setHitCount30d(5);
        ClassificationLabelEntity l2 = label("l-2", TENANT, "手机号", "c-1", "high");
        l2.setHitCount30d(3);
        when(labelRepo.findByTenantId(TENANT)).thenReturn(List.of(l1, l2));

        LabelStats stats = service.stats("l-1");

        assertThat(stats.totalCategories()).isEqualTo(1);
        assertThat(stats.totalLabels()).isEqualTo(2);
        assertThat(stats.criticalLabels()).isEqualTo(1);
        assertThat(stats.highLabels()).isEqualTo(1);
        assertThat(stats.totalHits30d()).isEqualTo(8);
        assertThat(stats.labelDetail()).isNotNull();
        assertThat(stats.labelDetail().id()).isEqualTo("l-1");
    }

    @Test
    void stats_nullLabelId_returnsNoDetail() {
        when(catRepo.findByTenantId(TENANT)).thenReturn(List.of());
        when(labelRepo.findByTenantId(TENANT)).thenReturn(List.of());

        LabelStats stats = service.stats(null);

        assertThat(stats.labelDetail()).isNull();
        assertThat(stats.totalLabels()).isZero();
    }

    // ---- helpers ----

    private ClassificationCategoryEntity cat(String id, String tenantId, String name, String parentId, int level) {
        ClassificationCategoryEntity e = new ClassificationCategoryEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setName(name);
        e.setParentId(parentId);
        e.setLevel(level);
        e.setColor("#7c5cff");
        e.setLabelCount(0);
        e.setCreatedAt(Instant.now());
        return e;
    }

    private ClassificationLabelEntity label(String id, String tenantId, String name,
                                            String categoryId, String sensitivity) {
        ClassificationLabelEntity e = new ClassificationLabelEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setCategoryId(categoryId);
        e.setName(name);
        e.setSensitivity(sensitivity);
        e.setColor("#7c5cff");
        e.setRuleIds("[]");
        e.setHitCount30d(0);
        e.setCreatedAt(Instant.now());
        return e;
    }
}

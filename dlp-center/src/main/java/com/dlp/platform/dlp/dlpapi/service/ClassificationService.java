package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.BindRulesResult;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.CategoryNode;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.ClassificationLabel;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.ClassificationPreviewResult;
import com.dlp.platform.dlp.dlpapi.api.ClassificationApi.LabelStats;
import com.dlp.platform.dlp.dlpapi.repository.ClassificationCategoryEntity;
import com.dlp.platform.dlp.dlpapi.repository.ClassificationCategoryJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.ClassificationLabelEntity;
import com.dlp.platform.dlp.dlpapi.repository.ClassificationLabelJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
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
 * DLP 数据分类服务（对接 /dlp/classification/*）。
 * 分类树/标签 CRUD = JPA（PostgreSQL，design.md §3.4 数据分级分类）。
 */
@Service
public class ClassificationService {

    private final ClassificationCategoryJpaRepository catRepo;
    private final ClassificationLabelJpaRepository labelRepo;
    private final TenantGuard guard;
    private final ObjectMapper objectMapper;

    public ClassificationService(ClassificationCategoryJpaRepository catRepo,
                                 ClassificationLabelJpaRepository labelRepo,
                                 TenantGuard guard, ObjectMapper objectMapper) {
        this.catRepo = catRepo;
        this.labelRepo = labelRepo;
        this.guard = guard;
        this.objectMapper = objectMapper;
    }

    public ClassificationApi.CategoryListResult categoryTree() {
        String tenantId = guard.currentTenantId();
        List<ClassificationCategoryEntity> all = catRepo.findByTenantId(tenantId).stream()
                .sorted(Comparator.comparing(ClassificationCategoryEntity::getLevel)
                        .thenComparing(ClassificationCategoryEntity::getId))
                .toList();
        Map<String, CategoryNode> byId = all.stream()
                .collect(Collectors.toMap(ClassificationCategoryEntity::getId, this::toNode, (a, b) -> a));
        List<CategoryNode> roots = new ArrayList<>();
        for (ClassificationCategoryEntity e : all) {
            CategoryNode node = byId.get(e.getId());
            if (e.getParentId() == null || e.getParentId().isBlank()) {
                roots.add(node);
            } else {
                CategoryNode parent = byId.get(e.getParentId());
                if (parent != null) parent.children().add(node);
                else roots.add(node);
            }
        }
        return new ClassificationApi.CategoryListResult(roots, all.size());
    }

    public CategoryNode createCategory(ClassificationApi.CreateCategoryPayload payload) {
        if (payload == null || payload.name() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "name 不能为空");
        }
        ClassificationCategoryEntity e = new ClassificationCategoryEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        e.setName(payload.name());
        e.setParentId(payload.parentId());
        e.setLevel(payload.parentId() == null || payload.parentId().isBlank() ? 1 : 2);
        e.setColor(payload.color() == null ? "#7c5cff" : payload.color());
        e.setLabelCount(0);
        e.setCreatedAt(Instant.now());
        catRepo.save(e);
        return toNode(e);
    }

    public Map<String, Object> updateCategory(String id, ClassificationApi.UpdateCategoryPayload payload) {
        ClassificationCategoryEntity e = requireOwnedCat(id);
        if (payload != null) {
            if (payload.name() != null) e.setName(payload.name());
            if (payload.color() != null) e.setColor(payload.color());
            if (payload.parentId() != null) e.setParentId(payload.parentId());
        }
        catRepo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("id", id);
        return r;
    }

    public Map<String, Object> deleteCategory(String id) {
        ClassificationCategoryEntity e = requireOwnedCat(id);
        catRepo.delete(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    public ClassificationApi.LabelListResult labels(String categoryId, String sensitivity, String keyword) {
        String tenantId = guard.currentTenantId();
        List<ClassificationLabel> items = labelRepo.findByTenantId(tenantId).stream()
                .filter(l -> categoryId == null || categoryId.isBlank() || categoryId.equals(l.getCategoryId()))
                .filter(l -> sensitivity == null || sensitivity.isBlank() || sensitivity.equalsIgnoreCase(l.getSensitivity()))
                .filter(l -> keyword == null || keyword.isBlank() || contains(l.getName(), keyword))
                .sorted(Comparator.comparing(ClassificationLabelEntity::getCreatedAt).reversed())
                .map(this::toLabelDto)
                .toList();
        return new ClassificationApi.LabelListResult(items, items.size());
    }

    public ClassificationLabel createLabel(ClassificationApi.CreateLabelPayload payload) {
        if (payload == null || payload.name() == null || payload.categoryId() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "name/categoryId 不能为空");
        }
        ClassificationLabelEntity e = new ClassificationLabelEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        e.setCategoryId(payload.categoryId());
        e.setName(payload.name());
        e.setSensitivity(payload.sensitivity() == null ? "medium" : payload.sensitivity());
        e.setColor(payload.color() == null ? "#7c5cff" : payload.color());
        e.setRuleIds(toJson(payload.ruleIds()));
        e.setHitCount30d(0);
        e.setCreatedAt(Instant.now());
        labelRepo.save(e);
        return toLabelDto(e);
    }

    public Map<String, Object> updateLabel(String id, ClassificationApi.UpdateLabelPayload payload) {
        ClassificationLabelEntity e = requireOwnedLabel(id);
        if (payload != null) {
            if (payload.name() != null) e.setName(payload.name());
            if (payload.categoryId() != null) e.setCategoryId(payload.categoryId());
            if (payload.sensitivity() != null) e.setSensitivity(payload.sensitivity());
            if (payload.color() != null) e.setColor(payload.color());
            if (payload.ruleIds() != null) e.setRuleIds(toJson(payload.ruleIds()));
        }
        labelRepo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("id", id);
        return r;
    }

    public Map<String, Object> deleteLabel(String id) {
        ClassificationLabelEntity e = requireOwnedLabel(id);
        labelRepo.delete(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    public BindRulesResult bindRules(String labelId, List<String> ruleIds) {
        ClassificationLabelEntity e = requireOwnedLabel(labelId);
        List<String> ids = ruleIds == null ? List.of() : ruleIds;
        e.setRuleIds(toJson(ids));
        labelRepo.save(e);
        return new BindRulesResult(toLabelDto(e), labelId, ids, true);
    }

    public ClassificationPreviewResult preview(List<String> ruleIds) {
        List<String> ids = ruleIds == null ? List.of() : ruleIds;
        List<Map<String, Object>> matched = ids.stream().map(rid -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", rid);
            m.put("name", "检测规则-" + rid);
            m.put("type", "keyword");
            m.put("severity", "high");
            m.put("confidence", 0.9);
            m.put("enabled", true);
            m.put("version", "1.0");
            return m;
        }).toList();
        return new ClassificationPreviewResult(
                "个人信息", "身份证号(PII)", "critical", "无冲突",
                List.of("阻断外发", "加密脱敏", "告警审批"), matched);
    }

    public LabelStats stats(String labelId) {
        String tenantId = guard.currentTenantId();
        List<ClassificationCategoryEntity> cats = catRepo.findByTenantId(tenantId);
        List<ClassificationLabelEntity> labels = labelRepo.findByTenantId(tenantId);
        ClassificationLabel detail = null;
        if (labelId != null && !labelId.isBlank()) {
            detail = labels.stream().filter(l -> labelId.equals(l.getId())).findFirst().map(this::toLabelDto).orElse(null);
        }
        return new LabelStats(
                cats.size(), labels.size(),
                labels.stream().filter(l -> "critical".equalsIgnoreCase(l.getSensitivity())).count(),
                labels.stream().filter(l -> "high".equalsIgnoreCase(l.getSensitivity())).count(),
                labels.stream().filter(l -> "medium".equalsIgnoreCase(l.getSensitivity())).count(),
                labels.stream().filter(l -> "low".equalsIgnoreCase(l.getSensitivity())).count(),
                labels.stream().mapToInt(l -> l.getHitCount30d() == null ? 0 : l.getHitCount30d()).sum(),
                detail
        );
    }

    // ---- helpers ----

    private ClassificationCategoryEntity requireOwnedCat(String id) {
        ClassificationCategoryEntity e = catRepo.findById(id)
                .orElseThrow(() -> new NotFoundException("分类不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private ClassificationLabelEntity requireOwnedLabel(String id) {
        ClassificationLabelEntity e = labelRepo.findById(id)
                .orElseThrow(() -> new NotFoundException("标签不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private CategoryNode toNode(ClassificationCategoryEntity e) {
        return new CategoryNode(e.getId(), e.getName(), e.getParentId(),
                e.getLevel() == null ? 1 : e.getLevel(), e.getColor(),
                e.getLabelCount() == null ? 0 : e.getLabelCount(), new ArrayList<>());
    }

    private ClassificationLabel toLabelDto(ClassificationLabelEntity e) {
        return new ClassificationLabel(
                e.getId(), e.getName(), e.getCategoryId(), e.getSensitivity(), e.getColor(),
                parseList(e.getRuleIds()), null,
                e.getHitCount30d() == null ? 0 : e.getHitCount30d(),
                e.getCreatedAt() == null ? null : e.getCreatedAt().toString()
        );
    }

    @SuppressWarnings("unchecked")
    private List<String> parseList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, List.class);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String toJson(Object o) {
        if (o == null) return null;
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception ex) {
            return null;
        }
    }

    private static boolean contains(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase());
    }
}

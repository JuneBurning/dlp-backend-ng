package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.ClassificationService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * DLP 数据分类控制器（对接 apps/web-antd/src/api/dlp/classification.ts，11 端点）。
 * 分类树/标签 CRUD = JPA（PostgreSQL）。
 */
@RestController
@RequestMapping("/api/dlp/classification")
public class ClassificationController {

    private final ClassificationService service;

    public ClassificationController(ClassificationService service) {
        this.service = service;
    }

    // ---- 分类 ----
    @GetMapping("/categories")
    public ApiResult<ClassificationApi.CategoryListResult> categoryTree() {
        return ApiResult.ok(service.categoryTree());
    }

    @PostMapping("/categories")
    public ApiResult<ClassificationApi.CategoryNode> createCategory(@RequestBody ClassificationApi.CreateCategoryPayload payload) {
        return ApiResult.ok(service.createCategory(payload));
    }

    @PutMapping("/categories/{id}")
    public ApiResult<Map<String, Object>> updateCategory(@PathVariable String id,
                                                         @RequestBody ClassificationApi.UpdateCategoryPayload payload) {
        return ApiResult.ok(service.updateCategory(id, payload));
    }

    @DeleteMapping("/categories/{id}")
    public ApiResult<Map<String, Object>> deleteCategory(@PathVariable String id) {
        return ApiResult.ok(service.deleteCategory(id));
    }

    // ---- 标签 ----
    @GetMapping("/labels")
    public ApiResult<ClassificationApi.LabelListResult> labels(
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String sensitivity,
            @RequestParam(required = false) String keyword) {
        return ApiResult.ok(service.labels(categoryId, sensitivity, keyword));
    }

    @PostMapping("/labels")
    public ApiResult<ClassificationApi.ClassificationLabel> createLabel(@RequestBody ClassificationApi.CreateLabelPayload payload) {
        return ApiResult.ok(service.createLabel(payload));
    }

    @PutMapping("/labels/{id}")
    public ApiResult<Map<String, Object>> updateLabel(@PathVariable String id,
                                                       @RequestBody ClassificationApi.UpdateLabelPayload payload) {
        return ApiResult.ok(service.updateLabel(id, payload));
    }

    @DeleteMapping("/labels/{id}")
    public ApiResult<Map<String, Object>> deleteLabel(@PathVariable String id) {
        return ApiResult.ok(service.deleteLabel(id));
    }

    @PostMapping("/labels/{labelId}/bind-rules")
    public ApiResult<ClassificationApi.BindRulesResult> bindRules(@PathVariable String labelId,
                                                                   @RequestBody Map<String, List<String>> body) {
        return ApiResult.ok(service.bindRules(labelId, body == null ? null : body.get("ruleIds")));
    }

    @PostMapping("/preview")
    public ApiResult<ClassificationApi.ClassificationPreviewResult> preview(@RequestBody Map<String, List<String>> body) {
        return ApiResult.ok(service.preview(body == null ? null : body.get("ruleIds")));
    }

    @GetMapping("/stats")
    public ApiResult<ClassificationApi.LabelStats> stats(@RequestParam(required = false) String labelId) {
        return ApiResult.ok(service.stats(labelId));
    }
}

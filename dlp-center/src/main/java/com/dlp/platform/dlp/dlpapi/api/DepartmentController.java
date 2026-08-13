package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.DepartmentService;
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
 * DLP 部门控制器（对接 apps/web-antd/src/api/dlp/user-mgmt-ext.ts 的部门 CRUD/用户/导入）。
 * GET /api/dlp/org/departments → 部门树；CRUD/用户/导入 → JPA 持久化（用户列表为代表性种子）。
 */
@RestController
@RequestMapping("/api/dlp/org")
public class DepartmentController {

    private final DepartmentService service;

    public DepartmentController(DepartmentService service) {
        this.service = service;
    }

    @GetMapping("/departments")
    public ApiResult<List<DepartmentApi.DepartmentNode>> departments() {
        return ApiResult.ok(service.tree());
    }

    @PostMapping("/departments")
    public ApiResult<DepartmentApi.DepartmentNode> create(@RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.create(payload));
    }

    @PutMapping("/departments/{id}")
    public ApiResult<DepartmentApi.DepartmentNode> update(@PathVariable String id,
                                                         @RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.update(id, payload));
    }

    @DeleteMapping("/departments/{id}")
    public ApiResult<Map<String, Object>> delete(@PathVariable String id) {
        return ApiResult.ok(service.delete(id));
    }

    @GetMapping("/departments/{deptId}/users")
    public ApiResult<Map<String, Object>> users(@PathVariable String deptId,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.users(deptId, page, pageSize));
    }

    @PostMapping("/departments/{deptId}/import")
    public ApiResult<Map<String, Object>> importUsers(@PathVariable String deptId) {
        return ApiResult.ok(service.importUsers(deptId));
    }
}

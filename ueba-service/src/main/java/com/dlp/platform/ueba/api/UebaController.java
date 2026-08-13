package com.dlp.platform.ueba.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.storage.LineageGraph;
import com.dlp.platform.ueba.service.UebaService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * UEBA REST 接口。统一返回 {@link ApiResult} 信封（对接 vue-vben-admin 前端）。
 * - GET  /api/ueba/entities                    实体清单（分页/过滤，前端 entity-master）
 * - GET  /api/ueba/entities/{id}/profile       实体画像（Req 6.1）
 * - GET  /api/ueba/entities/{id}/peer-group     同类群组（Req 6.4）
 * - GET  /api/ueba/entities/{id}/risk-score     风险评分（Req 6.5）
 * - POST /api/ueba/entities/{id}/graph         多跳关系图谱（Req 6.2/6.3/6.7）
 */
@RestController
@RequestMapping("/api/ueba/entities")
public class UebaController {

    private final UebaService service;

    public UebaController(UebaService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<Page<EntityListItem>> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResult.ok(service.listEntities(type, keyword, PageRequest.of(page, size)));
    }

    @GetMapping("/{entityId}/profile")
    public ApiResult<EntityProfile> profile(@PathVariable String entityId) {
        return ApiResult.ok(service.getEntityProfile(entityId));
    }

    @GetMapping("/{entityId}/peer-group")
    public ApiResult<PeerGroup> peerGroup(@PathVariable String entityId) {
        return ApiResult.ok(service.getPeerGroup(entityId));
    }

    @GetMapping("/{entityId}/risk-score")
    public ApiResult<EntityRiskScore> riskScore(@PathVariable String entityId) {
        return ApiResult.ok(service.scoreEntity(entityId));
    }

    @PostMapping("/{entityId}/graph")
    public ApiResult<LineageGraph> graph(@PathVariable String entityId, @Valid @RequestBody GraphRequest request) {
        return ApiResult.ok(service.getRelationshipGraph(entityId, request));
    }
}

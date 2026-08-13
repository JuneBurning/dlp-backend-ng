package com.dlp.platform.platformmgmt.auth.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 菜单接口（对接前端 core/menu.ts：GET /api/menu/all）。
 * 返回与 nitro mock 一致的 dashboard 菜单结构，保证前端侧边栏渲染不报错。
 * DLP 业务路由若为前端静态路由则由前端自行合并。
 */
@RestController
@RequestMapping("/api/menu")
public class MenuController {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record MenuNode(
            String name,
            String path,
            String component,
            String redirect,
            Map<String, Object> meta,
            List<MenuNode> children
    ) {
    }

    @GetMapping("/all")
    public ApiResult<List<MenuNode>> all() {
        return ApiResult.ok(dashboardMenu());
    }

    private List<MenuNode> dashboardMenu() {
        MenuNode analytics = new MenuNode(
                "Analytics", "/analytics", "/dashboard/analytics/index", null,
                meta("affixTab", true, "title", "page.dashboard.analytics"), null);
        MenuNode workspace = new MenuNode(
                "Workspace", "/workspace", "/dashboard/workspace/index", null,
                meta("title", "page.dashboard.workspace"), null);
        MenuNode dashboard = new MenuNode(
                "Dashboard", "/dashboard", null, "/analytics",
                meta("order", -1, "title", "page.dashboard.title"), List.of(analytics, workspace));
        return List.of(dashboard);
    }

    private static Map<String, Object> meta(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }
}

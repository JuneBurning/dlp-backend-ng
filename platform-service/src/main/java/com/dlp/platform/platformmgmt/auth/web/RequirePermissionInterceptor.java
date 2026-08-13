package com.dlp.platform.platformmgmt.auth.web;

import com.dlp.platform.common.rbac.RequirePermission;
import com.dlp.platform.platformmgmt.auth.service.PermissionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;

/**
 * 方法级权限拦截器（标准 RBAC 接口级鉴权，零新依赖：HandlerInterceptor）。
 *
 * <p>读取 Controller 方法/类上的 {@link RequirePermission} 注解，校验当前用户是否持有所需权限码（any-of）。
 * 持有通配 "*" 全量放行；无注解的方法透传；无权限→403 信封 {code:-1,data:null,message}（与
 * {@code AuthTenantContextFilter} 的 401 直写风格一致）。
 *
 * <p>权限码经 {@link PermissionService#permissionsOf} 实时查库（user_roles→role_permissions），
 * 角色重分配/角色权限变更在下一请求即生效，无需重签 token。
 *
 * <p>注册路径 {@code /api/dlp/**}（见 {@code PlatformServiceWebConfig}）；
 * 认证/用户信息/菜单等非 dlp 路径不受本拦截器约束。
 */
@Component
public class RequirePermissionInterceptor implements HandlerInterceptor {

    private final PermissionService permissionService;

    public RequirePermissionInterceptor(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if (!(handler instanceof HandlerMethod hm)) {
            return true;
        }
        RequirePermission anno = hm.getMethodAnnotation(RequirePermission.class);
        if (anno == null) {
            anno = hm.getBeanType().getAnnotation(RequirePermission.class);
        }
        if (anno == null) {
            return true;
        }
        CurrentUser cu = CurrentUserHolder.get();
        if (cu == null) {
            writeEnvelope(response, HttpServletResponse.SC_UNAUTHORIZED, "未授权：缺少登录上下文");
            return false;
        }
        Set<String> perms = permissionService.permissionsOf(cu.userId(), cu.tenantId());
        if (perms.contains("*")) {
            return true;
        }
        String[] required = anno.value();
        boolean allow = anno.requireAll()
                ? Arrays.stream(required).allMatch(perms::contains)
                : Arrays.stream(required).anyMatch(perms::contains);
        if (allow) {
            return true;
        }
        writeEnvelope(response, HttpServletResponse.SC_FORBIDDEN, "权限不足：缺少 " + String.join(" 或 ", required));
        return false;
    }

    private void writeEnvelope(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        // vben 信封：{code:-1, data:null, message}
        String body = "{\"code\":-1,\"data\":null,\"message\":\""
                + message.replace("\"", "\\\"") + "\"}";
        response.getWriter().write(body);
    }
}

package com.dlp.platform.platformmgmt.auth.web;

import com.dlp.platform.common.rbac.RequirePermission;
import com.dlp.platform.platformmgmt.auth.service.PermissionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * {@link RequirePermissionInterceptor} 单元测试（方法级 RBAC 接口鉴权）。
 *
 * <p>用 {@link HandlerMethod} 携带 {@link RequirePermission} 注解的方法作为 handler，
 * Mock {@link PermissionService#permissionsOf}，验证：
 * - 非 HandlerMethod / 无注解 → 放行；
 * - 持有 "*" 通配 → 放行；
 * - 持有所需码（any-of / all-of）→ 放行；
 * - 缺权限 → 403 信封；
 * - 无登录上下文 → 401 信封。
 */
@ExtendWith(MockitoExtension.class)
class RequirePermissionInterceptorTest {

    @Mock
    PermissionService permissionService;

    private RequirePermissionInterceptor interceptor;

    @BeforeEach
    void setup() {
        interceptor = new RequirePermissionInterceptor(permissionService);
    }

    @AfterEach
    void clearThreadLocal() {
        CurrentUserHolder.clear();
    }

    private CurrentUser user(String userId, String tenantId) {
        return new CurrentUser(userId, tenantId, "alice", java.util.List.of());
    }

    private MockHttpServletResponse preHandle(Object handler, CurrentUser cu) {
        HttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse res = new MockHttpServletResponse();
        if (cu != null) {
            CurrentUserHolder.set(cu);
        } else {
            CurrentUserHolder.clear();
        }
        try {
            interceptor.preHandle(req, res, handler);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return res;
    }

    /** 非 HandlerMethod（静态资源等）直接放行。 */
    @Test
    void preHandle_nonHandlerMethod_passes() throws Exception {
        MockHttpServletResponse res = preHandle("some-handler", null);
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_OK);
        assertThat(res.getContentAsString()).isEmpty();
    }

    /** 方法无注解、类无注解 → 放行。 */
    @Test
    void preHandle_missingAnnotation_passes() throws Exception {
        HandlerMethod hm = new HandlerMethod(new PlainHandler(),
                PlainHandler.class.getDeclaredMethod("plain"));
        MockHttpServletResponse res = preHandle(hm, user("u1", "t1"));
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_OK);
        assertThat(res.getContentAsString()).isEmpty();
    }

    /** 持有 "*" 通配 → 全量放行，不查具体码。 */
    @Test
    void preHandle_wildcardPermission_passes() throws Exception {
        when(permissionService.permissionsOf("u1", "t1")).thenReturn(Set.of("*"));
        HandlerMethod hm = new HandlerMethod(new AnnotatedHandler(),
                AnnotatedHandler.class.getDeclaredMethod("create"));
        MockHttpServletResponse res = preHandle(hm, user("u1", "t1"));
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_OK);
    }

    /** any-of：持有所需任一码 → 放行。 */
    @Test
    void preHandle_anyOf_hasRequired_passes() throws Exception {
        when(permissionService.permissionsOf("u1", "t1")).thenReturn(Set.of("users:read", "other"));
        HandlerMethod hm = new HandlerMethod(new AnnotatedHandler(),
                AnnotatedHandler.class.getDeclaredMethod("any"));
        MockHttpServletResponse res = preHandle(hm, user("u1", "t1"));
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_OK);
    }

    /** any-of：缺失所有所需码 → 403。 */
    @Test
    void preHandle_anyOf_lacksAll_returns403() throws Exception {
        when(permissionService.permissionsOf("u1", "t1")).thenReturn(Set.of("other"));
        HandlerMethod hm = new HandlerMethod(new AnnotatedHandler(),
                AnnotatedHandler.class.getDeclaredMethod("any"));
        MockHttpServletResponse res = preHandle(hm, user("u1", "t1"));
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_FORBIDDEN);
        assertThat(res.getContentAsString()).contains("\"code\":-1").contains("权限不足");
    }

    /** all-of：持有全部 → 放行。 */
    @Test
    void preHandle_allOf_hasAll_passes() throws Exception {
        when(permissionService.permissionsOf("u1", "t1"))
                .thenReturn(Set.of("users:read", "users:write"));
        HandlerMethod hm = new HandlerMethod(new AnnotatedHandler(),
                AnnotatedHandler.class.getDeclaredMethod("all"));
        MockHttpServletResponse res = preHandle(hm, user("u1", "t1"));
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_OK);
    }

    /** all-of：仅持有部分 → 403。 */
    @Test
    void preHandle_allOf_missingOne_returns403() throws Exception {
        when(permissionService.permissionsOf("u1", "t1"))
                .thenReturn(Set.of("users:read"));
        HandlerMethod hm = new HandlerMethod(new AnnotatedHandler(),
                AnnotatedHandler.class.getDeclaredMethod("all"));
        MockHttpServletResponse res = preHandle(hm, user("u1", "t1"));
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_FORBIDDEN);
    }

    /** 类级注解回退：方法无注解但类上有 → 按类注解鉴权。 */
    @Test
    void preHandle_classLevelAnnotationFallback() throws Exception {
        when(permissionService.permissionsOf("u1", "t1")).thenReturn(Set.of("class:perm"));
        HandlerMethod hm = new HandlerMethod(new ClassAnnotatedHandler(),
                ClassAnnotatedHandler.class.getDeclaredMethod("method"));
        MockHttpServletResponse res = preHandle(hm, user("u1", "t1"));
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_OK);
    }

    /** 无登录上下文 → 401 信封。 */
    @Test
    void preHandle_noCurrentUser_returns401() throws Exception {
        HandlerMethod hm = new HandlerMethod(new AnnotatedHandler(),
                AnnotatedHandler.class.getDeclaredMethod("create"));
        MockHttpServletResponse res = preHandle(hm, null);
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        assertThat(res.getContentAsString()).contains("\"code\":-1").contains("未授权");
    }

    // --- 测试 handler 固件 ---

    static class PlainHandler {
        void plain() {
        }
    }

    static class AnnotatedHandler {
        @RequirePermission("users:create")
        void create() {
        }

        @RequirePermission({"users:read", "users:write"})
        void any() {
        }

        @RequirePermission(value = {"users:read", "users:write"}, requireAll = true)
        void all() {
        }
    }

    @RequirePermission("class:perm")
    static class ClassAnnotatedHandler {
        void method() {
        }
    }
}

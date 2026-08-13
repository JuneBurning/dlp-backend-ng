package com.dlp.platform.platformmgmt.auth.web;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * {@link AuthTenantContextFilter} 单元测试。
 *
 * <p>直接实例化过滤器 + mock {@link JwtTokenService}，用 {@link MockHttpServletRequest}/
 * {@link MockHttpServletResponse} + 捕获型 {@link FilterChain}，验证：
 * - shouldNotFilter：公共路径/actuator 放行，其余不放行；
 * - 无/非 Bearer token → 401；
 * - token 解析失败 → 401；
 * - claims 缺 tenantId/userId → 401；
 * - 合法 Bearer → 注入 TenantContext + CurrentUser 并放行；finally 清理 ThreadLocal。
 *
 * <p>shouldNotFilter/doFilterInternal 为 protected，测试类位于同包可直访。
 */
@ExtendWith(MockitoExtension.class)
class AuthTenantContextFilterTest {

    @Mock
    JwtTokenService jwt;

    private AuthTenantContextFilter filter;

    @BeforeEach
    void setup() {
        List<String> publicPaths = List.of("/api/auth/login", "/api/auth/sms");
        AuthProperties props = new AuthProperties(
                "dlp-platform-secret-change-me-please-32bytes", 3600, 86400,
                publicPaths, null, null, null);
        filter = new AuthTenantContextFilter(new ObjectMapper(), jwt, props);
    }

    @AfterEach
    void clearThreadLocals() {
        TenantContextHolder.clear();
        CurrentUserHolder.clear();
    }

    // --- shouldNotFilter ---

    @Test
    void shouldNotFilter_publicPathInProps_returnsTrue() {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        assertThat(filter.shouldNotFilter(req)).isTrue();
    }

    @Test
    void shouldNotFilter_actuatorPath_returnsTrue() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/actuator/health");
        assertThat(filter.shouldNotFilter(req)).isTrue();
    }

    @Test
    void shouldNotFilter_protectedPath_returnsFalse() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        assertThat(filter.shouldNotFilter(req)).isFalse();
    }

    // --- doFilterInternal ---

    @Test
    void doFilter_missingBearerToken_returns401() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        AtomicBoolean chained = new AtomicBoolean();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilterInternal(req, res, (rq, rs) -> chained.set(true));

        assertThat(chained).isFalse();
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        assertThat(res.getContentAsString()).contains("\"code\":-1").contains("缺少 Bearer token");
        assertThat(TenantContextHolder.get()).isNull();
        assertThat(CurrentUserHolder.get()).isNull();
    }

    @Test
    void doFilter_nonBearerScheme_returns401() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader("Authorization", "Basic abc123");
        AtomicBoolean chained = new AtomicBoolean();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilterInternal(req, res, (rq, rs) -> chained.set(true));

        assertThat(chained).isFalse();
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
    }

    @Test
    void doFilter_tokenParseFails_returns401() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader("Authorization", "Bearer not-a-jwt");
        when(jwt.parseAccessToken("not-a-jwt")).thenThrow(new IllegalArgumentException("令牌签名非法"));

        AtomicBoolean chained = new AtomicBoolean();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilterInternal(req, res, (rq, rs) -> chained.set(true));

        assertThat(chained).isFalse();
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        assertThat(res.getContentAsString()).contains("令牌已失效");
    }

    @Test
    void doFilter_missingTenantClaim_returns401() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader("Authorization", "Bearer good.jwt.token");
        // claims 缺 tenantId
        when(jwt.parseAccessToken("good.jwt.token")).thenReturn(Map.of("userId", "u1"));

        AtomicBoolean chained = new AtomicBoolean();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilterInternal(req, res, (rq, rs) -> chained.set(true));

        assertThat(chained).isFalse();
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        assertThat(res.getContentAsString()).contains("缺少租户/用户信息");
    }

    @Test
    void doFilter_validBearer_setsContextAndChains_thenClears() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader("Authorization", "Bearer good.jwt.token");
        req.addHeader(ApiConstants.HEADER_REQUEST_ID, "req-123");

        Map<String, Object> claims = Map.of(
                "tenantId", "t-acme",
                "userId", "u-alice",
                "username", "alice",
                "roles", List.of("admin", "viewer"));
        when(jwt.parseAccessToken("good.jwt.token")).thenReturn(claims);

        AtomicBoolean chained = new AtomicBoolean();
        AtomicReference<TenantContext> capturedTenant = new AtomicReference<>();
        AtomicReference<CurrentUser> capturedUser = new AtomicReference<>();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilterInternal(req, res, (rq, rs) -> {
            chained.set(true);
            capturedTenant.set(TenantContextHolder.get());
            capturedUser.set(CurrentUserHolder.get());
        });

        assertThat(chained).isTrue();
        // chain 执行期间上下文已注入
        assertThat(capturedTenant.get()).isNotNull();
        assertThat(capturedTenant.get().getTenantId()).isEqualTo("t-acme");
        assertThat(capturedTenant.get().getRequestId()).isEqualTo("req-123");
        assertThat(capturedUser.get()).isNotNull();
        assertThat(capturedUser.get().userId()).isEqualTo("u-alice");
        assertThat(capturedUser.get().tenantId()).isEqualTo("t-acme");
        assertThat(capturedUser.get().username()).isEqualTo("alice");
        assertThat(capturedUser.get().roles()).containsExactly("admin", "viewer");
        // finally 清理
        assertThat(TenantContextHolder.get()).isNull();
        assertThat(CurrentUserHolder.get()).isNull();
    }

    @Test
    void doFilter_generatesRequestIdWhenHeaderAbsent() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader("Authorization", "Bearer good.jwt.token");
        // 不设 X-Request-Id 头 → 过滤器生成 UUID

        when(jwt.parseAccessToken("good.jwt.token")).thenReturn(Map.of(
                "tenantId", "t-acme", "userId", "u-alice", "username", "alice"));

        AtomicReference<TenantContext> capturedTenant = new AtomicReference<>();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilterInternal(req, res, (rq, rs) -> capturedTenant.set(TenantContextHolder.get()));

        assertThat(capturedTenant.get()).isNotNull();
        assertThat(capturedTenant.get().getRequestId()).isNotBlank();
    }

    @Test
    void doFilter_contextClearedEvenIfChainThrows() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader("Authorization", "Bearer good.jwt.token");
        when(jwt.parseAccessToken("good.jwt.token")).thenReturn(Map.of(
                "tenantId", "t-acme", "userId", "u-alice", "username", "alice"));

        MockHttpServletResponse res = new MockHttpServletResponse();
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() ->
                filter.doFilterInternal(req, res, (rq, rs) -> {
                    throw new RuntimeException("downstream boom");
                }))).isInstanceOf(RuntimeException.class);

        // finally 仍清理 ThreadLocal
        assertThat(TenantContextHolder.get()).isNull();
        assertThat(CurrentUserHolder.get()).isNull();
    }
}

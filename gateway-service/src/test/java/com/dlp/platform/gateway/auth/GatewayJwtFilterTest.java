package com.dlp.platform.gateway.auth;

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
 * {@link GatewayJwtFilter} 单元测试。
 *
 * <p>直接实例化 + mock {@link JwtTokenService}，验证：
 * - shouldNotFilter：OPTIONS / SSE endsWith("/stream") / publicPaths 放行，其余不放行；
 * - 无/非 Bearer token → 401；
 * - token 解析失败 → 401；
 * - claims 缺 tenantId → 401；
 * - 合法 Bearer → 注入 TenantContext 并放行；finally 清理 ThreadLocal。
 */
@ExtendWith(MockitoExtension.class)
class GatewayJwtFilterTest {

    @Mock
    JwtTokenService jwt;

    private GatewayJwtFilter filter;

    @BeforeEach
    void setup() {
        filter = new GatewayJwtFilter(new ObjectMapper(), jwt,
                List.of("/public/health", "/api/auth/login"));
    }

    @AfterEach
    void clearThreadLocal() {
        TenantContextHolder.clear();
    }

    // --- shouldNotFilter ---

    @Test
    void shouldNotFilter_optionsRequest_returnsTrue() {
        MockHttpServletRequest req = new MockHttpServletRequest("OPTIONS", "/api/dlp/policies");
        assertThat(filter.shouldNotFilter(req)).isTrue();
    }

    @Test
    void shouldNotFilter_sseStreamSuffix_returnsTrue() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/jobs/123/stream");
        assertThat(filter.shouldNotFilter(req)).isTrue();
    }

    @Test
    void shouldNotFilter_publicPathInList_returnsTrue() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/public/health");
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
    }

    @Test
    void doFilter_nonBearerScheme_returns401() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader("Authorization", "Basic xyz");
        AtomicBoolean chained = new AtomicBoolean();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilterInternal(req, res, (rq, rs) -> chained.set(true));

        assertThat(chained).isFalse();
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
    }

    @Test
    void doFilter_invalidToken_returns401() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader("Authorization", "Bearer bad.jwt.token");
        when(jwt.parseAccessToken("bad.jwt.token")).thenThrow(new IllegalArgumentException("令牌签名非法"));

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
        when(jwt.parseAccessToken("good.jwt.token")).thenReturn(Map.of("userId", "u1"));

        AtomicBoolean chained = new AtomicBoolean();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilterInternal(req, res, (rq, rs) -> chained.set(true));

        assertThat(chained).isFalse();
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        assertThat(res.getContentAsString()).contains("缺少租户信息");
    }

    @Test
    void doFilter_validBearer_setsTenantContextAndChains_thenClears() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader("Authorization", "Bearer good.jwt.token");
        when(jwt.parseAccessToken("good.jwt.token")).thenReturn(Map.of("tenantId", "t-acme"));

        AtomicBoolean chained = new AtomicBoolean();
        AtomicReference<TenantContext> capturedTenant = new AtomicReference<>();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilterInternal(req, res, (rq, rs) -> {
            chained.set(true);
            capturedTenant.set(TenantContextHolder.get());
        });

        assertThat(chained).isTrue();
        assertThat(capturedTenant.get()).isNotNull();
        assertThat(capturedTenant.get().getTenantId()).isEqualTo("t-acme");
        // finally 清理
        assertThat(TenantContextHolder.get()).isNull();
    }

    @Test
    void doFilter_contextClearedEvenIfChainThrows() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader("Authorization", "Bearer good.jwt.token");
        when(jwt.parseAccessToken("good.jwt.token")).thenReturn(Map.of("tenantId", "t-acme"));

        MockHttpServletResponse res = new MockHttpServletResponse();
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() ->
                filter.doFilterInternal(req, res, (rq, rs) -> {
                    throw new RuntimeException("downstream boom");
                }))).isInstanceOf(RuntimeException.class);

        assertThat(TenantContextHolder.get()).isNull();
    }
}

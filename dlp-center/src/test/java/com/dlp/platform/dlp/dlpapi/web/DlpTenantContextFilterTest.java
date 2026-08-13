package com.dlp.platform.dlp.dlpapi.web;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link DlpTenantContextFilter} 单元测试：直接实例化（真实 ObjectMapper + 父类 TenantContextFilter），
 * 用 MockHttpServletRequest/Response + 捕获型 FilterChain，验证 /stream 放行 + X-Tenant-Id 注入/拒绝。
 * 无 @SpringBootTest。
 */
class DlpTenantContextFilterTest {

    private DlpTenantContextFilter filter;

    @BeforeEach
    void setup() {
        filter = new DlpTenantContextFilter(new ObjectMapper());
    }

    @AfterEach
    void clearThreadLocals() {
        TenantContextHolder.clear();
    }

    // ---- shouldNotFilter ----

    @Test
    void shouldNotFilter_streamPath_returnsTrue() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/rtr/sessions/s1/stream");
        assertThat(filter.shouldNotFilter(req)).isTrue();
    }

    @Test
    void shouldNotFilter_actuatorPath_returnsTrue() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/actuator/health");
        assertThat(filter.shouldNotFilter(req)).isTrue();
    }

    @Test
    void shouldNotFilter_healthPath_returnsTrue() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/health");
        assertThat(filter.shouldNotFilter(req)).isTrue();
    }

    @Test
    void shouldNotFilter_errorPath_returnsTrue() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/error");
        assertThat(filter.shouldNotFilter(req)).isTrue();
    }

    @Test
    void shouldNotFilter_protectedPath_returnsFalse() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        assertThat(filter.shouldNotFilter(req)).isFalse();
    }

    @Test
    void shouldNotFilter_nonStreamSuffix_returnsFalse() {
        // 路径包含 stream 但不以 /stream 结尾 → 不放行
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/streams/x");
        assertThat(filter.shouldNotFilter(req)).isFalse();
    }

    // ---- doFilterInternal ----

    @Test
    void doFilter_validTenant_setsContextAndChains_thenClears() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader(ApiConstants.HEADER_TENANT_ID, "t-acme");
        req.addHeader(ApiConstants.HEADER_REQUEST_ID, "req-123");

        AtomicBoolean chained = new AtomicBoolean();
        AtomicReference<TenantContext> captured = new AtomicReference<>();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, (rq, rs) -> {
            chained.set(true);
            captured.set(TenantContextHolder.get());
        });

        assertThat(chained).isTrue();
        assertThat(captured.get()).isNotNull();
        assertThat(captured.get().getTenantId()).isEqualTo("t-acme");
        assertThat(captured.get().getRequestId()).isEqualTo("req-123");
        // finally 清理
        assertThat(TenantContextHolder.get()).isNull();
        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_OK);
    }

    @Test
    void doFilter_missingTenant_returns400() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        AtomicBoolean chained = new AtomicBoolean();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, (rq, rs) -> chained.set(true));

        assertThat(chained).isFalse();
        // 状态码 400（错误体由父类 TenantContextFilter.writeError 写入，于 platform-common 覆盖）
        assertThat(res.getStatus()).isEqualTo(ErrorCode.TENANT_CONTEXT_MISSING.statusCode());
        assertThat(TenantContextHolder.get()).isNull();
    }

    @Test
    void doFilter_blankTenant_returns400() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader(ApiConstants.HEADER_TENANT_ID, "   ");
        AtomicBoolean chained = new AtomicBoolean();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, (rq, rs) -> chained.set(true));

        assertThat(chained).isFalse();
        assertThat(res.getStatus()).isEqualTo(ErrorCode.TENANT_CONTEXT_MISSING.statusCode());
        assertThat(TenantContextHolder.get()).isNull();
    }

    @Test
    void doFilter_invalidTenantFormat_returns400() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        // 非法格式：以空格开头
        req.addHeader(ApiConstants.HEADER_TENANT_ID, " bad tenant");
        AtomicBoolean chained = new AtomicBoolean();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, (rq, rs) -> chained.set(true));

        assertThat(chained).isFalse();
        // 状态码 400（错误体由父类 TenantContextFilter.writeError 写入，于 platform-common 覆盖）
        assertThat(res.getStatus()).isEqualTo(ErrorCode.TENANT_CONTEXT_MISSING.statusCode());
        assertThat(TenantContextHolder.get()).isNull();
    }

    @Test
    void doFilter_generatesRequestIdWhenAbsent() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader(ApiConstants.HEADER_TENANT_ID, "t-acme");

        AtomicReference<TenantContext> captured = new AtomicReference<>();
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, (rq, rs) -> captured.set(TenantContextHolder.get()));

        assertThat(captured.get()).isNotNull();
        assertThat(captured.get().getRequestId()).isNotBlank();
        // 未提供 request-id 时生成了 UUID
        assertThat(captured.get().getRequestId()).isNotEqualTo("req-123");
    }

    @Test
    void doFilter_contextClearedEvenIfChainThrows() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dlp/policies");
        req.addHeader(ApiConstants.HEADER_TENANT_ID, "t-acme");
        MockHttpServletResponse res = new MockHttpServletResponse();

        assertThat(org.assertj.core.api.Assertions.catchThrowable(() ->
                filter.doFilter(req, res, (rq, rs) -> {
                    throw new RuntimeException("downstream boom");
                }))).isInstanceOf(RuntimeException.class);

        // finally 仍清理 ThreadLocal
        assertThat(TenantContextHolder.get()).isNull();
    }
}

package com.dlp.platform.common.api;

/**
 * 统一响应信封（对接 vue-vben-admin 前端拦截器；供 dlp-center / gateway 等非 platform-service 模块复用）。
 * 成功：{code:0, data:&lt;payload&gt;, message:"ok"}（前端只取 data）。
 * 错误仍由 platform-common GlobalExceptionHandler 返回 ErrorResponse（code 非 0 → 前端判错）。
 *
 * &lt;p&gt;注：platform-service 有其本地同名 record（platformmgmt.auth.api.ApiResult），两者并存互不影响。
 */
public record ApiResult<T>(int code, T data, String message) {

    public static <T> ApiResult<T> ok(T data) {
        return new ApiResult<>(0, data, "ok");
    }

    public static <T> ApiResult<T> ok() {
        return new ApiResult<>(0, null, "ok");
    }
}

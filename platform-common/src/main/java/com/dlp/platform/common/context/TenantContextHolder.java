package com.dlp.platform.common.context;

import com.dlp.platform.common.exception.TenantContextException;

/**
 * 基于 ThreadLocal 的租户上下文持有者。
 * 由 TenantContextFilter 在请求入口设置、出口清理。
 */
public final class TenantContextHolder {

    private static final ThreadLocal<TenantContext> HOLDER = new ThreadLocal<>();

    private TenantContextHolder() {
    }

    public static void set(TenantContext context) {
        HOLDER.set(context);
    }

    public static TenantContext get() {
        return HOLDER.get();
    }

    /** 获取当前上下文，缺失时抛 TenantContextException（Req 13.3）。 */
    public static TenantContext require() {
        TenantContext ctx = HOLDER.get();
        if (ctx == null) {
            throw new TenantContextException("租户上下文缺失");
        }
        return ctx;
    }

    /** 当前租户 ID，缺失时抛 TenantContextException。 */
    public static String requireTenantId() {
        return require().getTenantId();
    }

    public static void clear() {
        HOLDER.remove();
    }

    public static boolean isPresent() {
        return HOLDER.get() != null;
    }
}

package com.dlp.platform.platformmgmt.auth.web;

/**
 * 当前登录用户 ThreadLocal 持有者。由 {@link AuthTenantContextFilter} 设置/清理。
 * 与 platform-common {@code TenantContextHolder} 并行，仅 platform-service 使用。
 */
public final class CurrentUserHolder {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private CurrentUserHolder() {
    }

    public static void set(CurrentUser user) {
        HOLDER.set(user);
    }

    public static CurrentUser get() {
        return HOLDER.get();
    }

    /** 当前用户，缺失抛 IllegalState（应已被过滤器注入）。 */
    public static CurrentUser require() {
        CurrentUser user = HOLDER.get();
        if (user == null) {
            throw new IllegalStateException("当前用户上下文缺失");
        }
        return user;
    }

    public static void clear() {
        HOLDER.remove();
    }
}

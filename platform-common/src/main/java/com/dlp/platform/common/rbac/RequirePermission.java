package com.dlp.platform.common.rbac;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法/类型级权限要求注解（标准 RBAC 接口级鉴权）。
 *
 * <p>由 platform-service 的 {@code RequirePermissionInterceptor}（HandlerInterceptor）读取并校验：
 * 取当前用户的权限码集合，若包含 {@link #value()} 中任一即放行；{@link #requireAll()}=true 时需全部持有。
 * 权限码形如 {@code "users:create"}；用户持有通配 {@code "*"} 视为全量放行。
 *
 * <p>注解本身是纯元数据、零耦合，其他服务将来可复用（即便当前各服务不解析）。
 * 放 platform-common 而非 platform-service，便于跨服务共享。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    /** 所需权限码（any-of 语义：持有任一即放行）。 */
    String[] value();

    /** true 时改为 all-of 语义（需全部持有）。默认 false。 */
    boolean requireAll() default false;
}

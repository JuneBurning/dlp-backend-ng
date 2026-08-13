package com.dlp.platform.common.tenant;

/**
 * 租户注册表（Req 10.2/12.1）。供服务域校验"租户存在"。
 * 由 platform-service createTenant 注册；其他域（如 aidr）查询存在性。
 * 抽象接缝：内存实现为默认兜底，真实实现对接 PostgreSQL 租户表。
 */
public interface TenantRegistry {

    /** 注册一个已存在的租户。 */
    void register(String tenantId);

    /** 租户是否存在。 */
    boolean exists(String tenantId);
}

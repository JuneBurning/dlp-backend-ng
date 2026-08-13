package com.dlp.platform.common.api;

/** API 层共享常量。 */
public final class ApiConstants {

    /** 请求头：租户标识。 */
    public static final String HEADER_TENANT_ID = "X-Tenant-Id";
    /** 请求头：请求/链路标识。 */
    public static final String HEADER_REQUEST_ID = "X-Request-Id";
    /** 请求头：Agent 访问令牌。 */
    public static final String HEADER_AGENT_TOKEN = "X-Agent-Token";

    /** 默认页大小。 */
    public static final int DEFAULT_PAGE_SIZE = 20;
    /** 最小页大小。 */
    public static final int MIN_PAGE_SIZE = 1;
    /** 最大页大小。 */
    public static final int MAX_PAGE_SIZE = 100;
    /** 默认页码（从 1 开始）。 */
    public static final int DEFAULT_PAGE_NUMBER = 1;

    private ApiConstants() {
    }
}

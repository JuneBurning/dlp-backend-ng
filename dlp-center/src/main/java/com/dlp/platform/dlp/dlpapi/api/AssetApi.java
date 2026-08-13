package com.dlp.platform.dlp.dlpapi.api;

/**
 * DLP 资产 DTO（对接 apps/web-antd/src/api/dlp/assets.ts）。
 * 资产列表/软件目录/管控队列/上下文 = 静态种子（design.md §3.12，本批未接 Agent 实时上报）；
 * 应用管控策略 = JPA（PostgreSQL）。响应多用开放映射（前端结构化读取）。
 */
public final class AssetApi {

    private AssetApi() {
    }

    public record CreateAppControlPolicyPayload(String action, String appName, String endpoint, String reason) {
    }
}

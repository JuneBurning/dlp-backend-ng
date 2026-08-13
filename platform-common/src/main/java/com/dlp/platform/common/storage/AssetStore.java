package com.dlp.platform.common.storage;

import java.util.Optional;

/**
 * 资产信息富化接缝（host/ip/user → 资产上下文）。
 * 供 ETL/检测等链路富化 {@link com.dlp.platform.common.model.TelemetryEvent} 的 labels。
 * <p>抽象接缝：内存实现为默认兜底（可 seed，测试用），真实实现对接 OpenSearch 资产索引
 * （{@code dlp.asset.provider=opensearch}）。
 */
public interface AssetStore {

    /** 资产富化结果。 */
    record AssetInfo(
            String assetId,
            String hostname,
            String owner,
            String department,
            String criticality,
            String os,
            String location
    ) {
    }

    /**
     * 按 host/ip/user 任一匹配查资产（租户隔离，tenantId 必填）。
     *
     * @param tenantId 租户
     * @param host    事件来源主机名（可空）
     * @param ip      事件来源 IP（可空）
     * @param user    事件来源用户（可空）
     * @return 命中的资产信息；无命中或查询失败返回 {@link Optional#empty()}
     */
    Optional<AssetInfo> lookup(String tenantId, String host, String ip, String user);
}

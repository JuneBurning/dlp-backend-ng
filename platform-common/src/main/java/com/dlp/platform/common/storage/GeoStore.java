package com.dlp.platform.common.storage;

import java.util.Optional;

/**
 * IP 地理富化接缝（ip → 国家/城市/ASN）。
 * 供 ETL 富化 {@link com.dlp.platform.common.model.TelemetryEvent} 的 labels。
 * <p>抽象接缝：内存实现为默认兜底（可 seed），真实实现对接 HTTP GeoIP 服务
 * （{@code dlp.geo.provider=http}）。
 */
public interface GeoStore {

    /** 地理富化结果。 */
    record GeoInfo(
            String country,
            String countryCode,
            String city,
            String asn
    ) {
    }

    /**
     * 按 IP 查地理信息（租户隔离，tenantId 必填）。
     *
     * @param tenantId 租户
     * @param ip      事件来源 IP（可空）
     * @return 地理信息；无命中或查询失败返回 {@link Optional#empty()}
     */
    Optional<GeoInfo> lookup(String tenantId, String ip);
}

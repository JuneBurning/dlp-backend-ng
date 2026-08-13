package com.dlp.platform.etl.api;

import java.util.Map;

/**
 * ETL 域 API 模型（对齐前端 + 请求体）。
 */
public final class EtlApi {

    private EtlApi() {
    }

    /** 注册源配置请求。 */
    public record SourceConfigRequest(
            String sourceType,
            Boolean enabled,
            Long pollIntervalMs,
            Map<String, String> connectionParams
    ) {
    }
}

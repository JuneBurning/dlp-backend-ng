package com.dlp.platform.soar.domain;

import java.util.Map;

/** 第三方集成（Req 8.7）。 */
public record Integration(String integrationId, String tenantId, String name, Map<String, Object> config) {

    public Integration {
        config = config == null ? Map.of() : Map.copyOf(config);
    }
}

package com.dlp.platform.xdr.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** XDR 服务配置。 */
@ConfigurationProperties(prefix = "dlp.xdr")
public record XdrProperties(int correlateMin, int correlateMax) {
}

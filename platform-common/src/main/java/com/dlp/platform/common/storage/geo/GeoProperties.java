package com.dlp.platform.common.storage.geo;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** GeoIP 富化配置（{@code dlp.geo.*}）。 */
@ConfigurationProperties(prefix = "dlp.geo")
public class GeoProperties {

    /** provider: inmem（缺省）/ http。 */
    private String provider = "inmem";

    /** HTTP GeoIP 端点模板，{ip} 占位替换为查询 IP。 */
    private String httpUrlTemplate = "http://localhost:8089/geo/{ip}";

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getHttpUrlTemplate() {
        return httpUrlTemplate;
    }

    public void setHttpUrlTemplate(String httpUrlTemplate) {
        this.httpUrlTemplate = httpUrlTemplate;
    }
}

package com.dlp.platform.common.storage.opensearch;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * OpenSearch 连接配置。通过 dlp.search.opensearch.* 配置；
 * dlp.search.provider=opensearch 时启用 {@link OpenSearchAlertStore}。
 */
@ConfigurationProperties(prefix = "dlp.search.opensearch")
public class OpenSearchProperties {

    /** 主机名（不含协议）。 */
    private String host = "127.0.0.1";

    /** 端口。 */
    private int port = 9200;

    /** 协议：http 或 https。 */
    private String scheme = "http";

    /** 用户名（OpenSearch 安全插件启用时必填）。 */
    private String username = "admin";

    /** 密码。 */
    private String password = "admin";

    /** 告警索引名。 */
    private String alertIndex = "dlp-alerts";

    /** 遥测事件索引名。 */
    private String eventIndex = "dlp-events";

    /** 审计导出任务索引名（audit-service 的 ExportJobStore 真实实现使用）。 */
    private String exportJobIndex = "audit-export-jobs";

    /** 调查证据元数据索引名（investigation-service 的 EvidenceStore 真实实现使用）。 */
    private String evidenceIndex = "investigation-evidence";

    /** AIDR AI 应用清单索引名（aidr-service 的 AidrStore 真实实现使用）。 */
    private String aidrAppIndex = "aidr-ai-apps";

    /** AIDR 访问日志索引名（aidr-service 的 AidrStore 真实实现使用）。 */
    private String aidrAccessLogIndex = "aidr-access-logs";

    /** 资产富化索引名（OpenSearchAssetStore 真实实现使用，dlp.asset.provider=opensearch 时）。 */
    private String assetIndex = "dlp-assets";

    /** 是否信任自签证书（https + demo 证书时置 true）。 */
    private boolean trustSelfSigned = true;

    /** 是否在启动时自动创建索引与 mapping。 */
    private boolean autoInitIndex = true;

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getScheme() {
        return scheme;
    }

    public void setScheme(String scheme) {
        this.scheme = scheme;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getAlertIndex() {
        return alertIndex;
    }

    public void setAlertIndex(String alertIndex) {
        this.alertIndex = alertIndex;
    }

    public String getEventIndex() {
        return eventIndex;
    }

    public void setEventIndex(String eventIndex) {
        this.eventIndex = eventIndex;
    }

    public String getExportJobIndex() {
        return exportJobIndex;
    }

    public void setExportJobIndex(String exportJobIndex) {
        this.exportJobIndex = exportJobIndex;
    }

    public String getEvidenceIndex() {
        return evidenceIndex;
    }

    public void setEvidenceIndex(String evidenceIndex) {
        this.evidenceIndex = evidenceIndex;
    }

    public String getAidrAppIndex() {
        return aidrAppIndex;
    }

    public void setAidrAppIndex(String aidrAppIndex) {
        this.aidrAppIndex = aidrAppIndex;
    }

    public String getAidrAccessLogIndex() {
        return aidrAccessLogIndex;
    }

    public void setAidrAccessLogIndex(String aidrAccessLogIndex) {
        this.aidrAccessLogIndex = aidrAccessLogIndex;
    }

    public String getAssetIndex() {
        return assetIndex;
    }

    public void setAssetIndex(String assetIndex) {
        this.assetIndex = assetIndex;
    }

    public boolean isTrustSelfSigned() {
        return trustSelfSigned;
    }

    public void setTrustSelfSigned(boolean trustSelfSigned) {
        this.trustSelfSigned = trustSelfSigned;
    }

    public boolean isAutoInitIndex() {
        return autoInitIndex;
    }

    public void setAutoInitIndex(boolean autoInitIndex) {
        this.autoInitIndex = autoInitIndex;
    }
}

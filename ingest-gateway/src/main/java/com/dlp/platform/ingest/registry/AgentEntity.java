package com.dlp.platform.ingest.registry;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Agent JPA 实体（表 ingest_agents）。持久化 Agent 元数据 + 令牌哈希 + 配置。
 * 令牌原文只在注册时返回一次；DB 存 SHA-256 哈希（仿 platform_refresh_tokens）。
 */
@Entity
@Table(name = "ingest_agents")
public class AgentEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "agent_id", nullable = false, length = 64)
    private String agentId;

    @Column(name = "host", nullable = false, length = 256)
    private String host;

    @Column(name = "platform", length = 64)
    private String platform;

    @Column(name = "version", length = 64)
    private String version;

    @Column(name = "token_hash", nullable = false, unique = true, length = 128)
    private String tokenHash;

    @Column(name = "token_expires_at", nullable = false)
    private Instant tokenExpiresAt;

    @Column(name = "config_version", nullable = false)
    private Integer configVersion;

    @Lob
    @Column(name = "config", columnDefinition = "TEXT")
    private String config;

    @Lob
    @Column(name = "policy_refs", columnDefinition = "TEXT")
    private String policyRefs;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "enrolled_at", nullable = false)
    private Instant enrolledAt;

    @Column(name = "last_seen", nullable = false)
    private Instant lastSeen;

    public AgentEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getAgentId() { return agentId; }
    public void setAgentId(String agentId) { this.agentId = agentId; }
    public String getHost() { return host; }
    public void setHost(String host) { this.host = host; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }
    public Instant getTokenExpiresAt() { return tokenExpiresAt; }
    public void setTokenExpiresAt(Instant tokenExpiresAt) { this.tokenExpiresAt = tokenExpiresAt; }
    public Integer getConfigVersion() { return configVersion; }
    public void setConfigVersion(Integer configVersion) { this.configVersion = configVersion; }
    public String getConfig() { return config; }
    public void setConfig(String config) { this.config = config; }
    public String getPolicyRefs() { return policyRefs; }
    public void setPolicyRefs(String policyRefs) { this.policyRefs = policyRefs; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getEnrolledAt() { return enrolledAt; }
    public void setEnrolledAt(Instant enrolledAt) { this.enrolledAt = enrolledAt; }
    public Instant getLastSeen() { return lastSeen; }
    public void setLastSeen(Instant lastSeen) { this.lastSeen = lastSeen; }
}

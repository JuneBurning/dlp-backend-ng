package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 资产应用管控策略 JPA 实体（表 dlp_app_control_policies）。 */
@Entity
@Table(name = "dlp_app_control_policies")
public class AppControlPolicyEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "app_name", nullable = false, length = 256)
    private String appName;

    @Column(name = "action", length = 16)
    private String action;

    @Column(name = "endpoint", length = 128)
    private String endpoint;

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @Column(name = "risk_level", length = 16)
    private String riskLevel;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "user_name", length = 128)
    private String user;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public AppControlPolicyEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getAppName() { return appName; }
    public void setAppName(String appName) { this.appName = appName; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getUser() { return user; }
    public void setUser(String user) { this.user = user; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}

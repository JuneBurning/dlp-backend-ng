package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 告警时间线（表 dlp_alert_timeline）。mentions 存 JSON TEXT。 */
@Entity
@Table(name = "dlp_alert_timeline")
public class AlertTimelineEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "alert_id", nullable = false, length = 64)
    private String alertId;

    @Column(name = "type", length = 32)
    private String type;

    @Column(name = "operator", nullable = false, length = 128)
    private String operator;

    @Column(name = "operator_avatar", length = 256)
    private String operatorAvatar;

    @Column(name = "content", columnDefinition = "TEXT")
    private String content;

    @Column(name = "mentions", columnDefinition = "TEXT")
    private String mentions;

    @Column(name = "time", nullable = false)
    private Instant time;

    public AlertTimelineEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getAlertId() { return alertId; }
    public void setAlertId(String alertId) { this.alertId = alertId; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getOperator() { return operator; }
    public void setOperator(String operator) { this.operator = operator; }
    public String getOperatorAvatar() { return operatorAvatar; }
    public void setOperatorAvatar(String operatorAvatar) { this.operatorAvatar = operatorAvatar; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getMentions() { return mentions; }
    public void setMentions(String mentions) { this.mentions = mentions; }
    public Instant getTime() { return time; }
    public void setTime(Instant time) { this.time = time; }
}

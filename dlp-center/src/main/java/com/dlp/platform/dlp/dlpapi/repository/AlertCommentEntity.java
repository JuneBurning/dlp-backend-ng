package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 告警评论（表 dlp_alert_comments）。mentions 存 JSON TEXT。 */
@Entity
@Table(name = "dlp_alert_comments")
public class AlertCommentEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "alert_id", nullable = false, length = 64)
    private String alertId;

    @Column(name = "author", nullable = false, length = 128)
    private String author;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "mentions", columnDefinition = "TEXT")
    private String mentions;

    @Column(name = "time", nullable = false)
    private Instant time;

    public AlertCommentEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getAlertId() { return alertId; }
    public void setAlertId(String alertId) { this.alertId = alertId; }
    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getMentions() { return mentions; }
    public void setMentions(String mentions) { this.mentions = mentions; }
    public Instant getTime() { return time; }
    public void setTime(Instant time) { this.time = time; }
}

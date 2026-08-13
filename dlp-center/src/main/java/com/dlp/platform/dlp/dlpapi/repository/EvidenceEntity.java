package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * 证据中心 JPA 实体（表 dlp_evidence）。证据对象本体预留 object_key（ObjectStore/MinIO），
 * 本轮仅落 PostgreSQL 元数据。chainOfCustody/controlPoints/preview/linkedObjects/tags 存 JSON TEXT。
 */
@Entity
@Table(name = "dlp_evidence")
public class EvidenceEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "title", nullable = false, length = 512)
    private String title;

    @Column(name = "type", length = 32)
    private String type;

    @Column(name = "source", length = 32)
    private String source;

    @Column(name = "severity", length = 16)
    private String severity;

    @Column(name = "preservation_status", nullable = false, length = 32)
    private String preservationStatus;

    @Column(name = "hash", length = 128)
    private String hash;

    @Column(name = "size", length = 64)
    private String size;

    @Column(name = "owner", length = 128)
    private String owner;

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @Column(name = "tags", columnDefinition = "TEXT")
    private String tags;

    @Column(name = "linked_asset", length = 128)
    private String linkedAsset;

    @Column(name = "linked_event_id", length = 64)
    private String linkedEventId;

    @Column(name = "linked_incident_id", length = 64)
    private String linkedIncidentId;

    @Column(name = "retention", length = 64)
    private String retention;

    @Column(name = "collected_at", nullable = false)
    private Instant collectedAt;

    @Column(name = "chain_of_custody", columnDefinition = "TEXT")
    private String chainOfCustody;

    @Column(name = "control_points", columnDefinition = "TEXT")
    private String controlPoints;

    @Column(name = "preview", columnDefinition = "TEXT")
    private String preview;

    @Column(name = "linked_objects", columnDefinition = "TEXT")
    private String linkedObjects;

    @Column(name = "object_key", length = 256)
    private String objectKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public EvidenceEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getPreservationStatus() { return preservationStatus; }
    public void setPreservationStatus(String preservationStatus) { this.preservationStatus = preservationStatus; }
    public String getHash() { return hash; }
    public void setHash(String hash) { this.hash = hash; }
    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }
    public String getOwner() { return owner; }
    public void setOwner(String owner) { this.owner = owner; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public String getLinkedAsset() { return linkedAsset; }
    public void setLinkedAsset(String linkedAsset) { this.linkedAsset = linkedAsset; }
    public String getLinkedEventId() { return linkedEventId; }
    public void setLinkedEventId(String linkedEventId) { this.linkedEventId = linkedEventId; }
    public String getLinkedIncidentId() { return linkedIncidentId; }
    public void setLinkedIncidentId(String linkedIncidentId) { this.linkedIncidentId = linkedIncidentId; }
    public String getRetention() { return retention; }
    public void setRetention(String retention) { this.retention = retention; }
    public Instant getCollectedAt() { return collectedAt; }
    public void setCollectedAt(Instant collectedAt) { this.collectedAt = collectedAt; }
    public String getChainOfCustody() { return chainOfCustody; }
    public void setChainOfCustody(String chainOfCustody) { this.chainOfCustody = chainOfCustody; }
    public String getControlPoints() { return controlPoints; }
    public void setControlPoints(String controlPoints) { this.controlPoints = controlPoints; }
    public String getPreview() { return preview; }
    public void setPreview(String preview) { this.preview = preview; }
    public String getLinkedObjects() { return linkedObjects; }
    public void setLinkedObjects(String linkedObjects) { this.linkedObjects = linkedObjects; }
    public String getObjectKey() { return objectKey; }
    public void setObjectKey(String objectKey) { this.objectKey = objectKey; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}

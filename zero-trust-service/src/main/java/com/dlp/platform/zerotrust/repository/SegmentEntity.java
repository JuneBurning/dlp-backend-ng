package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Segment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 微隔离网段 JPA 实体（表 zt_segments）。 */
@Entity
@Table(name = "zt_segments")
public class SegmentEntity {

    @Id
    @Column(name = "segment_id", length = 64)
    private String segmentId;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", length = 128)
    private String name;

    @Column(name = "cidr", length = 64)
    private String cidr;

    public SegmentEntity() {
    }

    public SegmentEntity(String segmentId, String tenantId, String name, String cidr) {
        this.segmentId = segmentId;
        this.tenantId = tenantId;
        this.name = name;
        this.cidr = cidr;
    }

    public String getSegmentId() { return segmentId; }
    public void setSegmentId(String segmentId) { this.segmentId = segmentId; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCidr() { return cidr; }
    public void setCidr(String cidr) { this.cidr = cidr; }

    public Segment toDomain() {
        return new Segment(segmentId, tenantId, name, cidr);
    }
}

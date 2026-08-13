package com.dlp.platform.xdr.xdrapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * XDR 通用 JSON 数据实体（单表承载 18 类数据，以 kind 区分）。
 * item 类：多行，每行一条记录，服务层在内存过滤、分页、计算 stats。
 * blob 类：单行即完整响应。
 */
@Entity
@Table(name = "xdr_data")
public class XdrDataEntity {

    @Id
    @Column(name = "id", length = 96)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "kind", nullable = false, length = 48)
    private String kind;

    @Column(name = "seq")
    private int seq;

    // 用 text 列（而非 @Lob）：@Lob+String 在 PostgreSQL 会映射为 large object(oid)，
    // 与 TEXT 列不兼容；columnDefinition=text 在 H2/PostgreSQL 均正确。
    @Column(name = "payload", columnDefinition = "text")
    private String payload;

    public XdrDataEntity() {
    }

    public XdrDataEntity(String id, String tenantId, String kind, int seq, String payload) {
        this.id = id;
        this.tenantId = tenantId;
        this.kind = kind;
        this.seq = seq;
        this.payload = payload;
    }

    public String getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getKind() {
        return kind;
    }

    public int getSeq() {
        return seq;
    }

    public String getPayload() {
        return payload;
    }
}

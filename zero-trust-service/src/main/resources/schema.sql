-- 零信任网段表（PostgreSQL；H2 PG 模式兼容；幂等）
CREATE TABLE IF NOT EXISTS zt_segments (
    segment_id  VARCHAR(64)  PRIMARY KEY,
    tenant_id   VARCHAR(64)  NOT NULL,
    name        VARCHAR(128),
    cidr        VARCHAR(64)
);
CREATE INDEX IF NOT EXISTS idx_zt_segments_tenant ON zt_segments(tenant_id);

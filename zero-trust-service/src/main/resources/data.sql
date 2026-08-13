-- 网段种子（t-default，幂等）
INSERT INTO zt_segments (segment_id, tenant_id, name, cidr)
SELECT 'zt-seg-1','t-default','生产网段','10.0.0.0/24'
WHERE NOT EXISTS (SELECT 1 FROM zt_segments WHERE segment_id = 'zt-seg-1');
INSERT INTO zt_segments (segment_id, tenant_id, name, cidr)
SELECT 'zt-seg-2','t-default','办公网段','10.0.1.0/24'
WHERE NOT EXISTS (SELECT 1 FROM zt_segments WHERE segment_id = 'zt-seg-2');
INSERT INTO zt_segments (segment_id, tenant_id, name, cidr)
SELECT 'zt-seg-3','t-default','数据库网段','10.0.2.0/24'
WHERE NOT EXISTS (SELECT 1 FROM zt_segments WHERE segment_id = 'zt-seg-3');

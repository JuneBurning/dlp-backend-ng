-- 租户保留配置表（PostgreSQL；H2 PG 模式兼容；幂等）
CREATE TABLE IF NOT EXISTS retention_configs (
    tenant_id       VARCHAR(64)  PRIMARY KEY,
    retention_days  INT,
    hot_days        INT,
    warm_days       INT
);

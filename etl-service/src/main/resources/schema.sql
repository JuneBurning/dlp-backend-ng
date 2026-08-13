-- 租户外部数据源配置表（PostgreSQL；H2 PG 模式兼容；幂等）
CREATE TABLE IF NOT EXISTS etl_source_configs (
    id               VARCHAR(128) PRIMARY KEY,   -- tenantId|sourceType
    tenant_id        VARCHAR(64)  NOT NULL,
    source_type      VARCHAR(32)  NOT NULL,
    enabled          BOOLEAN      NOT NULL DEFAULT TRUE,
    poll_interval_ms BIGINT,
    connection_params TEXT                            -- JSON
);

-- ETL 运行历史表（租户级可观测，Req 14）
CREATE TABLE IF NOT EXISTS etl_runs (
    run_id      VARCHAR(64)  PRIMARY KEY,
    tenant_id   VARCHAR(64)  NOT NULL,
    source_type VARCHAR(32)  NOT NULL,
    started_at  TIMESTAMP    NOT NULL,
    finished_at TIMESTAMP,
    status      VARCHAR(16)  NOT NULL,
    accepted    BIGINT,
    rejected    BIGINT,
    errors      TEXT
);

-- ShedLock 分布式锁表（仿 compliance-service；JdbcLockProvider 使用）
CREATE TABLE IF NOT EXISTS shedlock (
    name       VARCHAR(64) PRIMARY KEY,
    lock_until TIMESTAMP,
    locked_at  TIMESTAMP,
    locked_by  VARCHAR(255)
);

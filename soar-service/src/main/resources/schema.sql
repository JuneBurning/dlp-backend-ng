-- SOAR 表（PostgreSQL；H2 PG 模式兼容；幂等）
CREATE TABLE IF NOT EXISTS soar_playbooks (
    playbook_id  VARCHAR(64)  PRIMARY KEY,
    tenant_id    VARCHAR(64)  NOT NULL,
    name         VARCHAR(256),
    steps        TEXT                            -- JSON: [{actionId, params}]
);
CREATE INDEX IF NOT EXISTS idx_soar_playbooks_tenant ON soar_playbooks(tenant_id);

CREATE TABLE IF NOT EXISTS soar_actions (
    action_id        VARCHAR(64)  PRIMARY KEY,
    tenant_id        VARCHAR(64)  NOT NULL,
    name             VARCHAR(256),
    required_params  TEXT,                          -- JSON: string[]
    fail_first_n     INT          NOT NULL DEFAULT 0,
    permanent_fail   BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX IF NOT EXISTS idx_soar_actions_tenant ON soar_actions(tenant_id);

CREATE TABLE IF NOT EXISTS soar_integrations (
    integration_id  VARCHAR(64)  PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    name            VARCHAR(256),
    config          TEXT                            -- JSON: Map
);
CREATE INDEX IF NOT EXISTS idx_soar_integrations_tenant ON soar_integrations(tenant_id);

CREATE TABLE IF NOT EXISTS soar_jobs (
    job_id           VARCHAR(64)  PRIMARY KEY,
    tenant_id        VARCHAR(64)  NOT NULL,
    playbook_id      VARCHAR(64),
    incident_id      VARCHAR(64),
    status           VARCHAR(32),
    total_steps      INT          NOT NULL DEFAULT 0,
    completed_steps INT          NOT NULL DEFAULT 0,
    last_error       TEXT,
    started_at       TIMESTAMP WITH TIME ZONE,
    finished_at      TIMESTAMP WITH TIME ZONE
);
CREATE INDEX IF NOT EXISTS idx_soar_jobs_tenant ON soar_jobs(tenant_id);
CREATE INDEX IF NOT EXISTS idx_soar_jobs_idem ON soar_jobs(tenant_id, playbook_id, incident_id);

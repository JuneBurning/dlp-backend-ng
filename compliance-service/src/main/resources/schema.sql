-- 合规报表域表（PostgreSQL；H2 PG 模式兼容；幂等；design.md §3.11 报表模板/调度 PG）

-- 报表模板
CREATE TABLE IF NOT EXISTS compliance_report_templates (
    id                       VARCHAR(64)  PRIMARY KEY,
    tenant_id                VARCHAR(64)  NOT NULL,
    name                     VARCHAR(256) NOT NULL,
    description              TEXT,
    category                 VARCHAR(32)  NOT NULL,     -- compliance|operational|executive|audit
    applicable_regulations  TEXT,                       -- JSON: string[]
    formats                  TEXT,                       -- JSON: string[] (PDF|DOCX|XLSX|HTML)
    estimated_pages          INT          NOT NULL DEFAULT 0,
    last_generated_at        TIMESTAMP WITH TIME ZONE,
    created_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at               TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_crt_templates_tenant ON compliance_report_templates(tenant_id);

-- 报表订阅（定时调度）
CREATE TABLE IF NOT EXISTS compliance_report_subscriptions (
    id            VARCHAR(64)  PRIMARY KEY,
    tenant_id     VARCHAR(64)  NOT NULL,
    template_id   VARCHAR(64)  NOT NULL,
    cron          VARCHAR(128) NOT NULL,
    cron_label    VARCHAR(256),
    recipients    TEXT,                       -- JSON: string[]
    format        VARCHAR(16)  NOT NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    last_sent_at  TIMESTAMP WITH TIME ZONE,
    next_send_at  TIMESTAMP WITH TIME ZONE
);
CREATE INDEX IF NOT EXISTS idx_crt_subs_tenant ON compliance_report_subscriptions(tenant_id);

-- 报表历史（已生成的报表归档）
CREATE TABLE IF NOT EXISTS compliance_report_history (
    id            VARCHAR(64)  PRIMARY KEY,
    tenant_id     VARCHAR(64)  NOT NULL,
    template_id   VARCHAR(64)  NOT NULL,
    template_name VARCHAR(256),
    name          VARCHAR(256) NOT NULL,
    generated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    generated_by  VARCHAR(128),
    size          VARCHAR(32),               -- 展示用：如 "1.2MB"
    format        VARCHAR(16)  NOT NULL,
    status        VARCHAR(16)  NOT NULL,     -- completed|failed
    download_url  VARCHAR(512),
    category      VARCHAR(32)  NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_crt_history_tenant ON compliance_report_history(tenant_id);
CREATE INDEX IF NOT EXISTS idx_crt_history_template ON compliance_report_history(tenant_id, template_id);

-- 报表生成任务（进度跟踪）
CREATE TABLE IF NOT EXISTS compliance_report_jobs (
    job_id        VARCHAR(64)  PRIMARY KEY,
    tenant_id     VARCHAR(64)  NOT NULL,
    template_id   VARCHAR(64)  NOT NULL,
    format        VARCHAR(16)  NOT NULL,
    status        VARCHAR(16)  NOT NULL,     -- pending|running|completed|failed
    progress      INT          NOT NULL DEFAULT 0,
    started_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at  TIMESTAMP WITH TIME ZONE,
    download_url  VARCHAR(512),
    error         TEXT
);
CREATE INDEX IF NOT EXISTS idx_crt_jobs_tenant ON compliance_report_jobs(tenant_id);

-- ShedLock 分布式锁表（多实例 worker/scheduler 互斥；JdbcLockProvider 用）
CREATE TABLE IF NOT EXISTS shedlock (
    name       VARCHAR(64)  PRIMARY KEY,
    lock_until TIMESTAMP WITH TIME ZONE,
    locked_at  TIMESTAMP WITH TIME ZONE,
    locked_by  VARCHAR(255)
);

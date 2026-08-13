-- dlp-center schema（H2 PostgreSQL 模式，in-memory）
-- 显式建表，配合 ddl-auto=none + spring.sql.init.mode=always。
-- 所有业务表均带 tenant_id 隔离键（design.md §6.4 多租户隔离）。
-- JSON 列存 TEXT，服务层用 ObjectMapper 解析（H2 PG 模式不支持 JSONB 操作符）。

-- 策略中心：策略主表 + 版本表（design.md §3.2 PostgreSQL）
CREATE TABLE IF NOT EXISTS dlp_policies (
    id               VARCHAR(64)  PRIMARY KEY,
    tenant_id        VARCHAR(64)  NOT NULL,
    policy_name      VARCHAR(256) NOT NULL,
    description      TEXT,
    policy_type      VARCHAR(64),                   -- data_security|behavior_audit|device_control|app_control|ai_security
    policy_mode      VARCHAR(32),                   -- block|approval|alert|monitor|encrypt_before_write
    data_category    VARCHAR(128),
    action           VARCHAR(64),                   -- block_alert|alert_encrypt|audit_alert|audit_only
    actions          TEXT,                          -- JSON: {action,severity,userMessage}
    conditions       TEXT,                          -- JSON: {channels,actionTypes,classificationIn,...}
    scope            TEXT,                          -- JSON: {departments,userCount,channels}
    priority         INT          NOT NULL DEFAULT 50,
    status           INT          NOT NULL DEFAULT 1,   -- 0=停用 1=启用
    enabled          BOOLEAN      NOT NULL DEFAULT TRUE,
    trigger_count    INT          NOT NULL DEFAULT 0,
    current_version  INT          NOT NULL DEFAULT 1,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_policies_tenant ON dlp_policies(tenant_id);

CREATE TABLE IF NOT EXISTS dlp_policy_versions (
    id            VARCHAR(64)  PRIMARY KEY,
    policy_id     VARCHAR(64)  NOT NULL,
    tenant_id     VARCHAR(64)  NOT NULL,
    version       INT          NOT NULL,
    change_log    TEXT,
    snapshot      TEXT,                            -- 发布时策略快照 JSON
    published_by  VARCHAR(128),
    published_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    status        VARCHAR(16)  NOT NULL DEFAULT 'active'   -- active|archived
);
CREATE INDEX IF NOT EXISTS idx_dlp_policy_versions_policy ON dlp_policy_versions(policy_id);

-- 部门树（DLP 敏感扫描页 getDepartmentTree 用；design.md §3.12 PostgreSQL）
CREATE TABLE IF NOT EXISTS dlp_departments (
    id              VARCHAR(64)  PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    name            VARCHAR(128) NOT NULL,
    parent_id       VARCHAR(64),
    level           INT          NOT NULL DEFAULT 1,
    manager_id      VARCHAR(64),
    manager_name    VARCHAR(128),
    user_count      INT          NOT NULL DEFAULT 0,
    avg_risk_score  INT          NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_departments_tenant ON dlp_departments(tenant_id);

-- 合规报表：订阅 CRUD（design.md §3.11 PostgreSQL 报表调度）
CREATE TABLE IF NOT EXISTS dlp_report_subscriptions (
    id            VARCHAR(64)  PRIMARY KEY,
    tenant_id     VARCHAR(64)  NOT NULL,
    template_id   VARCHAR(64)  NOT NULL,
    template_name VARCHAR(256),
    cron          VARCHAR(64),
    cron_label    VARCHAR(128),
    recipients    TEXT,                            -- JSON 数组
    format        VARCHAR(16),
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    last_sent_at  TIMESTAMP WITH TIME ZONE,
    next_send_at  TIMESTAMP WITH TIME ZONE
);
CREATE INDEX IF NOT EXISTS idx_dlp_report_subs_tenant ON dlp_report_subscriptions(tenant_id);

-- 数据发现·分类：分类树 + 标签（design.md §3.4 数据分级分类 = PostgreSQL）
CREATE TABLE IF NOT EXISTS dlp_classification_categories (
    id           VARCHAR(64)  PRIMARY KEY,
    tenant_id    VARCHAR(64)  NOT NULL,
    name         VARCHAR(128) NOT NULL,
    parent_id    VARCHAR(64),
    level        INT          NOT NULL DEFAULT 1,
    color        VARCHAR(32),
    label_count  INT          NOT NULL DEFAULT 0,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_class_cat_tenant ON dlp_classification_categories(tenant_id);

CREATE TABLE IF NOT EXISTS dlp_classification_labels (
    id            VARCHAR(64)  PRIMARY KEY,
    tenant_id     VARCHAR(64)  NOT NULL,
    category_id   VARCHAR(64)  NOT NULL,
    name          VARCHAR(128) NOT NULL,
    sensitivity   VARCHAR(16),                    -- critical|high|medium|low
    color         VARCHAR(32),
    rule_ids      TEXT,                            -- JSON 数组
    hit_count_30d INT          NOT NULL DEFAULT 0,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_class_label_tenant ON dlp_classification_labels(tenant_id);

-- 数据发现·检测规则（design.md §3.4 PostgreSQL；contextRules/exclusionRules/scope/testStats/validators 存 JSON TEXT）
CREATE TABLE IF NOT EXISTS dlp_detection_rules (
    id               VARCHAR(64)  PRIMARY KEY,
    tenant_id        VARCHAR(64)  NOT NULL,
    name             VARCHAR(256) NOT NULL,
    type             VARCHAR(32),                 -- keyword|regex|identifier|dictionary|edm|fingerprint|ml_classifier|ocr|builtin
    group_id         VARCHAR(64),
    severity         VARCHAR(16),                 -- critical|high|medium|low
    enabled          BOOLEAN      NOT NULL DEFAULT TRUE,
    pattern          TEXT,
    description      TEXT,
    confidence       DOUBLE PRECISION,
    context_rules    TEXT,                        -- JSON
    exclusion_rules  TEXT,                        -- JSON
    scope            TEXT,                        -- JSON
    test_stats       TEXT,                        -- JSON
    validators       TEXT,                        -- JSON
    hit_count        INT          NOT NULL DEFAULT 0,
    lifecycle        VARCHAR(16)  NOT NULL DEFAULT 'published',   -- draft|testing|published|deprecated
    version          VARCHAR(32)  NOT NULL DEFAULT '1.0',
    updated_by       VARCHAR(128),
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_detection_rules_tenant ON dlp_detection_rules(tenant_id);

-- 数据发现·资产应用管控策略（design.md §3.4 PostgreSQL；其余资产数据为静态种子）
CREATE TABLE IF NOT EXISTS dlp_app_control_policies (
    id          VARCHAR(64)  PRIMARY KEY,
    tenant_id   VARCHAR(64)  NOT NULL,
    app_name    VARCHAR(256) NOT NULL,
    action      VARCHAR(16),                     -- allow|block|monitor
    endpoint    VARCHAR(128),
    reason      TEXT,
    risk_level  VARCHAR(16),                     -- critical|high|medium|low
    status      VARCHAR(16)  NOT NULL DEFAULT 'active',
    user_name   VARCHAR(128),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_app_control_tenant ON dlp_app_control_policies(tenant_id);

-- 数据发现·扫描规则包（design.md §3.4 PostgreSQL；rules/approval/compatibleEngines/dataSources/lastTestResult/rollout/triggerActions 存 JSON TEXT）
CREATE TABLE IF NOT EXISTS dlp_scan_rule_packs (
    id                  VARCHAR(64)  PRIMARY KEY,
    tenant_id           VARCHAR(64)  NOT NULL,
    name                VARCHAR(256) NOT NULL,
    description         TEXT,
    category            VARCHAR(32),                 -- compliance|data-type|data-source|scenario|custom
    status              VARCHAR(32)  NOT NULL DEFAULT 'draft',   -- draft|testing|published|deprecated
    version             VARCHAR(32)  NOT NULL DEFAULT '1.0',
    rules               TEXT,                        -- JSON: RulePackItem[]
    approval            TEXT,                        -- JSON
    compatible_engines  TEXT,                        -- JSON array
    data_sources        TEXT,                        -- JSON array
    sensitivity_level   VARCHAR(32),
    false_positive_strategy VARCHAR(256),
    last_test_result    TEXT,                        -- JSON
    logic_mode          VARCHAR(16)  NOT NULL DEFAULT 'all',     -- all|any|weighted
    published_version  VARCHAR(32),
    rollout             TEXT,                        -- JSON
    trigger_actions     TEXT,                        -- JSON array
    schedule            VARCHAR(64),
    created_by          VARCHAR(128),
    published_at        TIMESTAMP WITH TIME ZONE,
    hit_count_7d        INT          NOT NULL DEFAULT 0,
    accuracy            DOUBLE PRECISION,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_scan_rule_packs_tenant ON dlp_scan_rule_packs(tenant_id);

-- 数据发现·敏感扫描任务 + 发现（design.md §3.4 PostgreSQL；pathScopes/fileTypes/excludePatterns 存 JSON TEXT）
CREATE TABLE IF NOT EXISTS dlp_scan_tasks (
    id                      VARCHAR(64)  PRIMARY KEY,
    tenant_id               VARCHAR(64)  NOT NULL,
    name                    VARCHAR(256) NOT NULL,
    status                  VARCHAR(32)  NOT NULL DEFAULT 'draft',
    execution_mode          VARCHAR(32),
    strategy_mode           VARCHAR(32),
    evidence_mode           VARCHAR(32),
    rule_pack_id            VARCHAR(64),
    rule_pack_version      VARCHAR(32),
    path_scopes             TEXT,                          -- JSON array
    file_types              TEXT,                          -- JSON array
    exclude_patterns        TEXT,                          -- JSON array
    agent_ids               TEXT,                          -- JSON array（扫描目标 agent）
    progress               INT          NOT NULL DEFAULT 0,
    target_count           INT          NOT NULL DEFAULT 0,
    completed_target_count INT          NOT NULL DEFAULT 0,
    scanned_files          BIGINT       NOT NULL DEFAULT 0,
    scanned_bytes          BIGINT       NOT NULL DEFAULT 0,
    finding_count          INT          NOT NULL DEFAULT 0,
    high_risk_finding_count INT         NOT NULL DEFAULT 0,
    total_files            BIGINT,
    total_bytes            BIGINT,
    max_file_size_mb       INT,
    max_concurrency        INT,
    report_interval_sec    INT,
    cron                   VARCHAR(64),
    schedule_at            TIMESTAMP WITH TIME ZONE,
    started_at             TIMESTAMP WITH TIME ZONE,
    finished_at            TIMESTAMP WITH TIME ZONE,
    last_progress_at       TIMESTAMP WITH TIME ZONE,
    created_by             VARCHAR(128),
    created_at             TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_scan_tasks_tenant ON dlp_scan_tasks(tenant_id);

CREATE TABLE IF NOT EXISTS dlp_scan_findings (
    id              VARCHAR(64)  PRIMARY KEY,
    task_id         VARCHAR(64)  NOT NULL,
    tenant_id       VARCHAR(64)  NOT NULL,
    agent_id        VARCHAR(64),
    category        VARCHAR(64),
    confidence      DOUBLE PRECISION,
    evidence_ref    VARCHAR(256),
    file_hash       VARCHAR(128),
    file_path       VARCHAR(512),
    file_size       BIGINT,
    rule_id         VARCHAR(64),
    rule_name       VARCHAR(128),
    severity        VARCHAR(16),
    masked_snippet  TEXT,
    found_at        TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_scan_findings_task ON dlp_scan_findings(task_id);
CREATE INDEX IF NOT EXISTS idx_dlp_scan_findings_tenant ON dlp_scan_findings(tenant_id);

-- Agent 注册表（合并运行时：ingest 模块的 AgentRegistry 持久化到此）
CREATE TABLE IF NOT EXISTS ingest_agents (
    id                VARCHAR(64)  PRIMARY KEY,
    tenant_id         VARCHAR(64)  NOT NULL,
    agent_id          VARCHAR(64)  NOT NULL,
    host              VARCHAR(256) NOT NULL,
    platform          VARCHAR(64),
    version           VARCHAR(64),
    token_hash        VARCHAR(128) NOT NULL UNIQUE,
    token_expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    config_version    INT          NOT NULL DEFAULT 1,
    config            TEXT,                            -- JSON
    policy_refs       TEXT,                            -- JSON array
    status            VARCHAR(16)  NOT NULL DEFAULT 'online',
    enrolled_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    last_seen         TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_ingest_agents_tenant_agent ON ingest_agents(tenant_id, agent_id);
CREATE INDEX IF NOT EXISTS idx_ingest_agents_tenant ON ingest_agents(tenant_id);

-- ======================================================================
-- 告警与事件闭环（SOC 分析师工作面 / 案例管理，对接 alert-rules.ts / alerts.ts /
-- alert-workflow.ts / incidents.ts / evidence-center.ts / dashboard.ts）
-- 机器告警摄取层仍由 OpenSearch AlertStore 承载；此处为 PostgreSQL 案例管理层。
-- JSON 列存 TEXT，服务层用 ObjectMapper 解析（H2 PG 模式不支持 JSONB 操作符）。
-- ======================================================================

-- 告警规则主表
CREATE TABLE IF NOT EXISTS dlp_alert_rules (
    id                VARCHAR(64)  PRIMARY KEY,
    tenant_id         VARCHAR(64)  NOT NULL,
    name              VARCHAR(256) NOT NULL,
    description       TEXT,
    type              VARCHAR(32),                  -- aggregation|correlation|escalation|suppression
    severity          VARCHAR(16),                  -- critical|high|medium|low
    lifecycle         VARCHAR(16)  NOT NULL DEFAULT 'draft',  -- draft|testing|published|archived
    enabled           BOOLEAN      NOT NULL DEFAULT TRUE,
    version           INT          NOT NULL DEFAULT 1,
    hit_count         INT          NOT NULL DEFAULT 0,
    sources           TEXT,                         -- JSON: AlertRuleSource[]
    tags              TEXT,                         -- JSON: string[]
    condition_group   TEXT,                         -- JSON: RuleConditionGroup
    actions           TEXT,                         -- JSON: RuleAction[]
    scope             TEXT,                         -- JSON: AlertRuleScope
    governance        TEXT,                         -- JSON: AlertRuleGovernance
    threshold         TEXT,                         -- JSON: {count, field}
    time_window       TEXT,                         -- JSON: {unit, value}
    mitre_mappings    TEXT,                         -- JSON: MitreMapping[]
    validation        TEXT,                         -- JSON: AlertRuleValidation
    created_by        VARCHAR(128),
    last_updated_by   VARCHAR(128),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_alert_rules_tenant ON dlp_alert_rules(tenant_id);

-- 告警规则版本快照
CREATE TABLE IF NOT EXISTS dlp_alert_rule_versions (
    id              VARCHAR(64)  PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    rule_id         VARCHAR(64)  NOT NULL,
    version         INT          NOT NULL,
    change_type     VARCHAR(32),                   -- created|updated|published|status_changed|archived
    change_summary  TEXT,
    changed_by      VARCHAR(128),
    changed_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    snapshot        TEXT                            -- JSON: Partial<AlertRule>
);
CREATE INDEX IF NOT EXISTS idx_dlp_alert_rule_versions_rule ON dlp_alert_rule_versions(rule_id);
CREATE INDEX IF NOT EXISTS idx_dlp_alert_rule_versions_tenant ON dlp_alert_rule_versions(tenant_id);

-- 告警队列（分析师工作面）：富化 + 工作流字段
CREATE TABLE IF NOT EXISTS dlp_alerts (
    id               VARCHAR(64)  PRIMARY KEY,
    tenant_id        VARCHAR(64)  NOT NULL,
    alert_store_id  VARCHAR(64),                   -- 可选：关联 OpenSearch AlertStore 中的机器告警
    severity         VARCHAR(16),                  -- critical|high|medium|low
    title            VARCHAR(512) NOT NULL,
    description      TEXT,
    user_account     VARCHAR(128),
    hostname         VARCHAR(256),
    source           VARCHAR(64),                  -- dlp|hids|nids|ueba|aidr|...
    time             TIMESTAMP WITH TIME ZONE,      -- 告警发生时间
    status           VARCHAR(16)  NOT NULL DEFAULT 'open',  -- open|investigating|closed
    file_path        VARCHAR(512),
    file_size        BIGINT,
    dest_url         VARCHAR(512),
    rule_id          VARCHAR(64),
    rule_name        VARCHAR(128),
    assignee         VARCHAR(128),
    sla_deadline     TIMESTAMP WITH TIME ZONE,
    group_id         VARCHAR(64),
    aggregation_key VARCHAR(128),
    disposal_report  TEXT,                          -- JSON: DisposalReport
    closed_at        TIMESTAMP WITH TIME ZONE,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_alerts_tenant ON dlp_alerts(tenant_id);
CREATE INDEX IF NOT EXISTS idx_dlp_alerts_status ON dlp_alerts(status);
CREATE INDEX IF NOT EXISTS idx_dlp_alerts_severity ON dlp_alerts(severity);
CREATE INDEX IF NOT EXISTS idx_dlp_alerts_group ON dlp_alerts(group_id);
CREATE INDEX IF NOT EXISTS idx_dlp_alerts_assignee ON dlp_alerts(assignee);

-- 告警分组（聚合视图）
CREATE TABLE IF NOT EXISTS dlp_alert_groups (
    id              VARCHAR(64)  PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    title           VARCHAR(512) NOT NULL,
    severity        VARCHAR(16),
    rule_name       VARCHAR(128),
    aggregation_key VARCHAR(128) NOT NULL,
    member_count    INT          NOT NULL DEFAULT 0,
    first_time      TIMESTAMP WITH TIME ZONE,
    last_time       TIMESTAMP WITH TIME ZONE,
    entities        TEXT,                          -- JSON: string[]
    status          VARCHAR(16)  NOT NULL DEFAULT 'open',
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_alert_groups_tenant ON dlp_alert_groups(tenant_id);

-- 告警评论
CREATE TABLE IF NOT EXISTS dlp_alert_comments (
    id          VARCHAR(64)  PRIMARY KEY,
    tenant_id   VARCHAR(64)  NOT NULL,
    alert_id    VARCHAR(64)  NOT NULL,
    author      VARCHAR(128) NOT NULL,
    content     TEXT         NOT NULL,
    mentions    TEXT,                          -- JSON: string[]
    time        TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_alert_comments_alert ON dlp_alert_comments(alert_id);
CREATE INDEX IF NOT EXISTS idx_dlp_alert_comments_tenant ON dlp_alert_comments(tenant_id);

-- 告警时间线
CREATE TABLE IF NOT EXISTS dlp_alert_timeline (
    id              VARCHAR(64)  PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    alert_id        VARCHAR(64)  NOT NULL,
    type            VARCHAR(32),                   -- assign|transfer|comment|status_change|close
    operator        VARCHAR(128) NOT NULL,
    operator_avatar VARCHAR(256),
    content         TEXT,
    mentions        TEXT,                          -- JSON: string[]
    time            TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_alert_timeline_alert ON dlp_alert_timeline(alert_id);
CREATE INDEX IF NOT EXISTS idx_dlp_alert_timeline_tenant ON dlp_alert_timeline(tenant_id);

-- 安全事件（案件）
CREATE TABLE IF NOT EXISTS dlp_incidents (
    id           VARCHAR(64)  PRIMARY KEY,
    tenant_id    VARCHAR(64)  NOT NULL,
    title        VARCHAR(512) NOT NULL,
    severity     VARCHAR(16),                       -- critical|high|medium|low
    status       VARCHAR(16)  NOT NULL DEFAULT 'open',  -- open|investigating|resolved|closed
    assignee     VARCHAR(128),
    description  TEXT,
    risk_score   DOUBLE PRECISION,
    alert_count  INT          NOT NULL DEFAULT 0,
    duration     VARCHAR(64),                       -- 展示用字符串
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_incidents_tenant ON dlp_incidents(tenant_id);
CREATE INDEX IF NOT EXISTS idx_dlp_incidents_status ON dlp_incidents(status);

-- 事件-告警关联表
CREATE TABLE IF NOT EXISTS dlp_incident_alerts (
    incident_id  VARCHAR(64)  NOT NULL,
    alert_id     VARCHAR(64)  NOT NULL,
    PRIMARY KEY (incident_id, alert_id)
);

-- 证据中心
CREATE TABLE IF NOT EXISTS dlp_evidence (
    id                  VARCHAR(64)  PRIMARY KEY,
    tenant_id           VARCHAR(64)  NOT NULL,
    title               VARCHAR(512) NOT NULL,
    type                VARCHAR(32),                    -- file|ioc|mail|pcap|process|screenshot|timeline|web-session
    source              VARCHAR(32),                    -- AIDR|DLP|HIDS|NIDS|UEBA
    severity            VARCHAR(16),                    -- critical|high|medium|low
    preservation_status VARCHAR(32)  NOT NULL DEFAULT 'collecting',  -- collecting|preserved|reviewing|archived|exported
    hash                VARCHAR(128),
    size                VARCHAR(64),
    owner               VARCHAR(128),
    summary             TEXT,
    tags                TEXT,                            -- JSON: string[]
    linked_asset        VARCHAR(128),
    linked_event_id     VARCHAR(64),
    linked_incident_id  VARCHAR(64),
    retention           VARCHAR(64),
    collected_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    chain_of_custody    TEXT,                            -- JSON: [{action, actor, time}]
    control_points      TEXT,                            -- JSON: string[]
    preview             TEXT,                            -- JSON: {highlights, lines}
    linked_objects      TEXT,                            -- JSON: [{label, value, route}]
    object_key          VARCHAR(256),                    -- 预留：ObjectStore(MinIO) 对象键
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_evidence_tenant ON dlp_evidence(tenant_id);
CREATE INDEX IF NOT EXISTS idx_dlp_evidence_status ON dlp_evidence(preservation_status);

-- 行为规则（对接 behavior-rules.ts；规则主体存 rule_json TEXT，标量列用于过滤/统计）
CREATE TABLE IF NOT EXISTS dlp_behavior_rules (
    id                VARCHAR(64)  PRIMARY KEY,
    tenant_id         VARCHAR(64)  NOT NULL,
    name              VARCHAR(256) NOT NULL,
    channel           VARCHAR(32),                  -- device|email|file|im|network|process|screen
    severity          VARCHAR(16),                  -- critical|high|medium|low
    action            VARCHAR(16),                  -- alert|approval|block|monitor
    mode              VARCHAR(16),                  -- approval|audit|enforce
    priority          VARCHAR(8),                   -- p1|p2|p3|p4
    enabled           BOOLEAN      NOT NULL DEFAULT TRUE,
    publish_status    VARCHAR(16)  NOT NULL DEFAULT 'draft',  -- draft|published
    hit_count         INT          NOT NULL DEFAULT 0,
    rule_json         TEXT,                         -- JSON: 完整 BehaviorRule 主体
    last_published_at TIMESTAMP WITH TIME ZONE,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dlp_behavior_rules_tenant ON dlp_behavior_rules(tenant_id);
CREATE INDEX IF NOT EXISTS idx_dlp_behavior_rules_channel ON dlp_behavior_rules(channel);

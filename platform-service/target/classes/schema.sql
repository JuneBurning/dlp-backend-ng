-- platform-service schema（H2 PostgreSQL 模式，in-memory）
-- 显式建表，配合 ddl-auto=none + spring.sql.init.mode=always。
-- 所有业务表均带 tenant_id 隔离键（Req 13.1）。

CREATE TABLE IF NOT EXISTS platform_tenants (
    id                    VARCHAR(64)  PRIMARY KEY,
    name                  VARCHAR(128) NOT NULL,
    parent_id             VARCHAR(64),
    status                VARCHAR(32)  NOT NULL,           -- active|suspended|trial
    isolation_mode        VARCHAR(32)  NOT NULL,           -- logical|physical
    plan                  VARCHAR(64)  NOT NULL DEFAULT 'enterprise',
    admin_contact         VARCHAR(128),
    data_retention_days   INT          NOT NULL DEFAULT 90,
    hot_tier_days         INT          NOT NULL DEFAULT 7,
    warm_tier_days        INT          NOT NULL DEFAULT 30,
    org_unit_count        INT          NOT NULL DEFAULT 0,
    admin_seat_count      INT          NOT NULL DEFAULT 0,
    protected_entity_count INT         NOT NULL DEFAULT 0,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS platform_users (
    id                  VARCHAR(64)  PRIMARY KEY,
    tenant_id           VARCHAR(64)  NOT NULL,
    username            VARCHAR(128) NOT NULL UNIQUE,
    password_hash       VARCHAR(255) NOT NULL,
    real_name           VARCHAR(128),
    avatar              VARCHAR(512),
    email               VARCHAR(128),
    phone               VARCHAR(64),
    department          VARCHAR(128),
    status              VARCHAR(32)  NOT NULL,             -- active|disabled|locked
    mfa_enabled         BOOLEAN      NOT NULL DEFAULT FALSE,
    ldap_dn             VARCHAR(512),
    login_fail_count    INT          NOT NULL DEFAULT 0,
    locked_until        TIMESTAMP WITH TIME ZONE,
    last_login          TIMESTAMP WITH TIME ZONE,
    risk_score          INT          NOT NULL DEFAULT 0,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS platform_roles (
    id           VARCHAR(64)  PRIMARY KEY,
    tenant_id    VARCHAR(64)  NOT NULL,
    name         VARCHAR(128) NOT NULL,
    description  VARCHAR(512),
    built_in     BOOLEAN      NOT NULL DEFAULT FALSE,
    force_mfa    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS platform_refresh_tokens (
    id           VARCHAR(64)  PRIMARY KEY,
    user_id      VARCHAR(64)  NOT NULL,
    tenant_id    VARCHAR(64)  NOT NULL,
    token_hash   VARCHAR(255) NOT NULL UNIQUE,
    expires_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked      BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS platform_audit_logs (
    id                VARCHAR(64)  PRIMARY KEY,
    tenant_id         VARCHAR(64)  NOT NULL,
    time              TIMESTAMP WITH TIME ZONE NOT NULL,
    operator          VARCHAR(128) NOT NULL,
    operator_ip       VARCHAR(64),
    operation_type    VARCHAR(64)  NOT NULL,
    operation_target  VARCHAR(256),
    result            VARCHAR(16)  NOT NULL,               -- success|failure
    error_message     TEXT,
    before_snapshot   TEXT,                                -- JSON
    after_snapshot    TEXT,                                -- JSON
    session_id        VARCHAR(64),
    user_agent        VARCHAR(512)
);

CREATE INDEX IF NOT EXISTS idx_users_tenant        ON platform_users(tenant_id);
CREATE INDEX IF NOT EXISTS idx_roles_tenant        ON platform_roles(tenant_id);
CREATE INDEX IF NOT EXISTS idx_refresh_user         ON platform_refresh_tokens(user_id);
CREATE INDEX IF NOT EXISTS idx_audit_tenant_time   ON platform_audit_logs(tenant_id, time);

-- RBAC 关系表（标准 RBAC：用户-角色多对多、角色-权限多对多、权限定义表）
CREATE TABLE IF NOT EXISTS platform_permissions (
    code         VARCHAR(64)  PRIMARY KEY,                 -- 权限码，如 'users:create'；'*' 为通配
    name         VARCHAR(128) NOT NULL,
    resource     VARCHAR(64)  NOT NULL,                    -- 资源，如 'users'；'*' 通配
    action       VARCHAR(64)  NOT NULL,                    -- 动作，如 'create'；'*' 通配
    description  VARCHAR(512),
    built_in     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS platform_user_roles (
    user_id      VARCHAR(64)  NOT NULL,
    role_id      VARCHAR(64)  NOT NULL,
    tenant_id    VARCHAR(64)  NOT NULL,
    assigned_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (tenant_id, user_id, role_id)              -- 复合主键 = 防重复分配（Req 12.4）
);

CREATE TABLE IF NOT EXISTS platform_role_permissions (
    role_id          VARCHAR(64) NOT NULL,
    permission_code  VARCHAR(64) NOT NULL,
    tenant_id        VARCHAR(64) NOT NULL,
    PRIMARY KEY (tenant_id, role_id, permission_code)
);

CREATE TABLE IF NOT EXISTS platform_mfa_sessions (
    id           VARCHAR(64)  PRIMARY KEY,
    tenant_id    VARCHAR(64)  NOT NULL,
    user_id      VARCHAR(64)  NOT NULL,
    code         VARCHAR(64)  NOT NULL,
    issued_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    failures     INT          NOT NULL DEFAULT 0,
    locked_until TIMESTAMP WITH TIME ZONE
);

-- TOTP/SMS MFA 凭据：每用户至多一条（user_id 唯一）。totp_secret / backup_codes 落库前 AES-256-GCM 加密。
CREATE TABLE IF NOT EXISTS platform_user_mfa (
    id            VARCHAR(64)  PRIMARY KEY,
    tenant_id     VARCHAR(64)  NOT NULL,
    user_id       VARCHAR(64)  NOT NULL UNIQUE,
    mfa_type      VARCHAR(16)  NOT NULL DEFAULT 'totp',   -- totp|sms
    totp_secret   VARCHAR(512),
    phone_number  VARCHAR(64),
    backup_codes  TEXT,                                    -- AES 密文 JSON 数组
    is_enabled    BOOLEAN      NOT NULL DEFAULT FALSE,
    bound_at      TIMESTAMP WITH TIME ZONE,
    last_used_at  TIMESTAMP WITH TIME ZONE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    FOREIGN KEY (user_id) REFERENCES platform_users(id)
);

-- MFA 待挑战令牌（镜像 platform_refresh_tokens 的 DB 哈希存储模式，无 Redis 依赖）。
-- /login 命中 MFA 时签发 mfaToken（原文返前端、SHA-256 哈希入库），/mfa/verify 消费。
CREATE TABLE IF NOT EXISTS platform_mfa_tokens (
    id           VARCHAR(64)  PRIMARY KEY,
    user_id      VARCHAR(64)  NOT NULL,
    tenant_id    VARCHAR(64)  NOT NULL,
    token_hash   VARCHAR(255) NOT NULL UNIQUE,
    expires_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    consumed     BOOLEAN      NOT NULL DEFAULT FALSE,
    failures     INT          NOT NULL DEFAULT 0,
    locked_until TIMESTAMP WITH TIME ZONE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_user_roles_user    ON platform_user_roles(user_id);
CREATE INDEX IF NOT EXISTS idx_user_roles_role     ON platform_user_roles(role_id);
CREATE INDEX IF NOT EXISTS idx_role_perms_role     ON platform_role_permissions(role_id);
CREATE INDEX IF NOT EXISTS idx_role_perms_code     ON platform_role_permissions(permission_code);
CREATE INDEX IF NOT EXISTS idx_mfa_user            ON platform_mfa_sessions(tenant_id, user_id);
CREATE INDEX IF NOT EXISTS idx_mfa_tokens_user     ON platform_mfa_tokens(user_id);
CREATE INDEX IF NOT EXISTS idx_user_mfa_tenant     ON platform_user_mfa(tenant_id);

-- 兼容已部署 PG：为 platform_users 补 ldap_dn 列（IF NOT EXISTS 对 PG/H2 均幂等）。
ALTER TABLE platform_users ADD COLUMN IF NOT EXISTS ldap_dn VARCHAR(512);

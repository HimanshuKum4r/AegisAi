-- ============================================================
-- AegisAI Enterprise Gateway - Initial Schema
-- V1: Complete production-grade PostgreSQL schema
-- ============================================================

-- Enable UUID extension
CREATE EXTENSION IF NOT EXISTS "pgcrypto";
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- ============================================================
-- ENUMS
-- ============================================================

CREATE TYPE policy_category AS ENUM (
    'PII_SCAN', 'SECRET_SCAN', 'PROMPT_INJECTION', 'TOXICITY',
    'COMPLIANCE', 'MODEL_BLOCKLIST', 'KEYWORD_FILTER', 'CUSTOM'
);

CREATE TYPE policy_action AS ENUM ('ALLOW', 'MASK', 'BLOCK', 'WARN', 'AUDIT');
CREATE TYPE policy_severity AS ENUM ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL');
CREATE TYPE audit_event_type AS ENUM (
    'LOGIN', 'LOGOUT', 'LOGIN_FAILED', 'TOKEN_REFRESHED', 'TOKEN_REVOKED',
    'USER_CREATED', 'USER_UPDATED', 'USER_DEACTIVATED', 'USER_LOCKED',
    'ROLE_ASSIGNED', 'ROLE_REMOVED', 'PERMISSION_CHANGED',
    'POLICY_CREATED', 'POLICY_UPDATED', 'POLICY_DELETED', 'POLICY_ENABLED', 'POLICY_DISABLED',
    'GATEWAY_REQUEST_ALLOWED', 'GATEWAY_REQUEST_BLOCKED', 'GATEWAY_REQUEST_MASKED',
    'API_KEY_CREATED', 'API_KEY_ROTATED', 'API_KEY_REVOKED',
    'DEPARTMENT_CREATED', 'DEPARTMENT_UPDATED', 'DEPARTMENT_DELETED',
    'BUDGET_ALERT_TRIGGERED', 'BUDGET_EXCEEDED',
    'PASSWORD_RESET_REQUESTED', 'PASSWORD_RESET_COMPLETED',
    'EMAIL_VERIFIED'
);

CREATE TYPE api_key_status AS ENUM ('ACTIVE', 'REVOKED', 'EXPIRED');
CREATE TYPE budget_alert_status AS ENUM ('ACTIVE', 'ACKNOWLEDGED', 'RESOLVED');

-- ============================================================
-- TENANTS
-- ============================================================

CREATE TABLE tenants (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(255) NOT NULL,
    domain      VARCHAR(255) NOT NULL UNIQUE,
    slug        VARCHAR(100) NOT NULL UNIQUE,
    plan        VARCHAR(50)  NOT NULL DEFAULT 'FREE',
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    max_users   INT          NOT NULL DEFAULT 50,
    max_departments INT      NOT NULL DEFAULT 10,
    budget_limit DECIMAL(12,4) NOT NULL DEFAULT 0.0,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_tenants_domain ON tenants(domain);
CREATE INDEX idx_tenants_slug ON tenants(slug);
CREATE INDEX idx_tenants_is_active ON tenants(is_active);

-- ============================================================
-- DEPARTMENTS
-- ============================================================

CREATE TABLE departments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID         NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    name            VARCHAR(255) NOT NULL,
    description     TEXT,
    budget_limit    DECIMAL(12,4) NOT NULL DEFAULT 0.0,
    monthly_budget  DECIMAL(12,4) NOT NULL DEFAULT 0.0,
    current_spend   DECIMAL(12,4) NOT NULL DEFAULT 0.0,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(tenant_id, name)
);

CREATE INDEX idx_departments_tenant_id ON departments(tenant_id);
CREATE INDEX idx_departments_is_active ON departments(is_active);

-- ============================================================
-- PERMISSIONS
-- ============================================================

CREATE TABLE permissions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(100) NOT NULL UNIQUE,
    description TEXT,
    category    VARCHAR(100) NOT NULL,
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_permissions_name ON permissions(name);
CREATE INDEX idx_permissions_category ON permissions(category);

-- ============================================================
-- ROLES
-- ============================================================

CREATE TABLE roles (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id   UUID         REFERENCES tenants(id) ON DELETE CASCADE,
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    is_system   BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(tenant_id, name)
);

CREATE INDEX idx_roles_tenant_id ON roles(tenant_id);
CREATE INDEX idx_roles_name ON roles(name);
CREATE INDEX idx_roles_is_system ON roles(is_system);

-- ============================================================
-- ROLE_PERMISSIONS (M2M)
-- ============================================================

CREATE TABLE role_permissions (
    role_id       UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    granted_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (role_id, permission_id)
);

CREATE INDEX idx_role_permissions_role_id ON role_permissions(role_id);
CREATE INDEX idx_role_permissions_permission_id ON role_permissions(permission_id);

-- ============================================================
-- USERS
-- ============================================================

CREATE TABLE users (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID         NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    email               VARCHAR(255) NOT NULL UNIQUE,
    password_hash       VARCHAR(255) NOT NULL,
    first_name          VARCHAR(100),
    last_name           VARCHAR(100),
    is_active           BOOLEAN      NOT NULL DEFAULT TRUE,
    is_email_verified   BOOLEAN      NOT NULL DEFAULT FALSE,
    is_locked           BOOLEAN      NOT NULL DEFAULT FALSE,
    failed_login_count  INT          NOT NULL DEFAULT 0,
    last_login_at       TIMESTAMP,
    password_changed_at TIMESTAMP,
    email_verify_token  VARCHAR(255),
    password_reset_token VARCHAR(255),
    password_reset_expires TIMESTAMP,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_users_tenant_id ON users(tenant_id);
CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_is_active ON users(is_active);
CREATE INDEX idx_users_tenant_email ON users(tenant_id, email);

-- ============================================================
-- USER_ROLES (M2M)
-- ============================================================

CREATE TABLE user_roles (
    user_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id    UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    assigned_by UUID REFERENCES users(id),
    PRIMARY KEY (user_id, role_id)
);

CREATE INDEX idx_user_roles_user_id ON user_roles(user_id);
CREATE INDEX idx_user_roles_role_id ON user_roles(role_id);

-- ============================================================
-- DEPARTMENT_MEMBERSHIPS
-- ============================================================

CREATE TABLE department_memberships (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    department_id   UUID NOT NULL REFERENCES departments(id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_in_dept    VARCHAR(100) NOT NULL DEFAULT 'MEMBER',
    joined_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(department_id, user_id)
);

CREATE INDEX idx_dept_memberships_dept_id ON department_memberships(department_id);
CREATE INDEX idx_dept_memberships_user_id ON department_memberships(user_id);

-- ============================================================
-- REFRESH TOKENS
-- ============================================================

CREATE TABLE refresh_tokens (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash      VARCHAR(255) NOT NULL UNIQUE,
    device_info     TEXT,
    ip_address      VARCHAR(45),
    is_revoked      BOOLEAN      NOT NULL DEFAULT FALSE,
    expires_at      TIMESTAMP    NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_used_at    TIMESTAMP
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens(user_id);
CREATE INDEX idx_refresh_tokens_token_hash ON refresh_tokens(token_hash);
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens(expires_at);
CREATE INDEX idx_refresh_tokens_is_revoked ON refresh_tokens(is_revoked);

-- ============================================================
-- API KEYS
-- ============================================================

CREATE TABLE api_keys (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID         NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    department_id   UUID         REFERENCES departments(id) ON DELETE SET NULL,
    user_id         UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name            VARCHAR(255) NOT NULL,
    key_prefix      VARCHAR(20)  NOT NULL,
    key_hash        VARCHAR(255) NOT NULL UNIQUE,
    scopes          TEXT[]       NOT NULL DEFAULT ARRAY['GATEWAY_ACCESS'],
    status          api_key_status NOT NULL DEFAULT 'ACTIVE',
    last_used_at    TIMESTAMP,
    expires_at      TIMESTAMP,
    rate_limit_rpm  INT          NOT NULL DEFAULT 60,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_api_keys_tenant_id ON api_keys(tenant_id);
CREATE INDEX idx_api_keys_user_id ON api_keys(user_id);
CREATE INDEX idx_api_keys_key_hash ON api_keys(key_hash);
CREATE INDEX idx_api_keys_key_prefix ON api_keys(key_prefix);
CREATE INDEX idx_api_keys_status ON api_keys(status);

-- ============================================================
-- POLICIES
-- ============================================================

CREATE TABLE policies (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID              NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    name                VARCHAR(255)      NOT NULL,
    description         TEXT,
    category            policy_category   NOT NULL,
    action              policy_action     NOT NULL DEFAULT 'BLOCK',
    severity            policy_severity   NOT NULL DEFAULT 'HIGH',
    rules               JSONB             NOT NULL DEFAULT '[]',
    confidence_threshold DECIMAL(5,4)     NOT NULL DEFAULT 0.8,
    is_active           BOOLEAN           NOT NULL DEFAULT TRUE,
    version             INT               NOT NULL DEFAULT 1,
    priority            INT               NOT NULL DEFAULT 100,
    created_by          UUID              REFERENCES users(id),
    updated_by          UUID              REFERENCES users(id),
    created_at          TIMESTAMP         NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP         NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(tenant_id, name, version)
);

CREATE INDEX idx_policies_tenant_id ON policies(tenant_id);
CREATE INDEX idx_policies_category ON policies(category);
CREATE INDEX idx_policies_is_active ON policies(is_active);
CREATE INDEX idx_policies_tenant_active ON policies(tenant_id, is_active);
CREATE INDEX idx_policies_rules ON policies USING GIN(rules);

-- ============================================================
-- TELEMETRY LOGS
-- ============================================================

CREATE TABLE telemetry_logs (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID            NOT NULL REFERENCES tenants(id),
    department_id       UUID            REFERENCES departments(id),
    user_id             UUID            REFERENCES users(id),
    api_key_id          UUID            REFERENCES api_keys(id),
    correlation_id      VARCHAR(50),
    provider            VARCHAR(100)    NOT NULL,
    model               VARCHAR(255)    NOT NULL,
    prompt_tokens       INT             NOT NULL DEFAULT 0,
    completion_tokens   INT             NOT NULL DEFAULT 0,
    total_tokens        INT             NOT NULL DEFAULT 0,
    cost_usd            DECIMAL(12,8)   NOT NULL DEFAULT 0.0,
    latency_ms          BIGINT          NOT NULL DEFAULT 0,
    action_taken        policy_action   NOT NULL DEFAULT 'ALLOW',
    has_pii             BOOLEAN         NOT NULL DEFAULT FALSE,
    has_secrets         BOOLEAN         NOT NULL DEFAULT FALSE,
    has_injection       BOOLEAN         NOT NULL DEFAULT FALSE,
    scan_results        JSONB           NOT NULL DEFAULT '[]',
    issues_triggered    TEXT[]          NOT NULL DEFAULT ARRAY[]::TEXT[],
    is_streaming        BOOLEAN         NOT NULL DEFAULT FALSE,
    status_code         INT,
    error_message       TEXT,
    created_at          TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_telemetry_tenant_id ON telemetry_logs(tenant_id);
CREATE INDEX idx_telemetry_department_id ON telemetry_logs(department_id);
CREATE INDEX idx_telemetry_user_id ON telemetry_logs(user_id);
CREATE INDEX idx_telemetry_provider ON telemetry_logs(provider);
CREATE INDEX idx_telemetry_model ON telemetry_logs(model);
CREATE INDEX idx_telemetry_action ON telemetry_logs(action_taken);
CREATE INDEX idx_telemetry_created_at ON telemetry_logs(created_at DESC);
CREATE INDEX idx_telemetry_tenant_created ON telemetry_logs(tenant_id, created_at DESC);
CREATE INDEX idx_telemetry_has_pii ON telemetry_logs(has_pii) WHERE has_pii = TRUE;
CREATE INDEX idx_telemetry_has_secrets ON telemetry_logs(has_secrets) WHERE has_secrets = TRUE;
CREATE INDEX idx_telemetry_has_injection ON telemetry_logs(has_injection) WHERE has_injection = TRUE;
CREATE INDEX idx_telemetry_scan_results ON telemetry_logs USING GIN(scan_results);

-- ============================================================
-- AUDIT LOGS
-- ============================================================

CREATE TABLE audit_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID             REFERENCES tenants(id),
    user_id         UUID             REFERENCES users(id),
    event_type      audit_event_type NOT NULL,
    resource_type   VARCHAR(100),
    resource_id     VARCHAR(255),
    action          VARCHAR(255)     NOT NULL,
    description     TEXT,
    ip_address      VARCHAR(45),
    user_agent      TEXT,
    correlation_id  VARCHAR(50),
    metadata        JSONB            NOT NULL DEFAULT '{}',
    is_success      BOOLEAN          NOT NULL DEFAULT TRUE,
    error_message   TEXT,
    created_at      TIMESTAMP        NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_audit_tenant_id ON audit_logs(tenant_id);
CREATE INDEX idx_audit_user_id ON audit_logs(user_id);
CREATE INDEX idx_audit_event_type ON audit_logs(event_type);
CREATE INDEX idx_audit_created_at ON audit_logs(created_at DESC);
CREATE INDEX idx_audit_tenant_event ON audit_logs(tenant_id, event_type);
CREATE INDEX idx_audit_resource ON audit_logs(resource_type, resource_id);

-- ============================================================
-- BUDGET ALERTS
-- ============================================================

CREATE TABLE budget_alerts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID                NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    department_id   UUID                REFERENCES departments(id) ON DELETE CASCADE,
    threshold       INT                 NOT NULL,
    message         TEXT                NOT NULL,
    current_spend   DECIMAL(12,4)       NOT NULL,
    budget_limit    DECIMAL(12,4)       NOT NULL,
    status          budget_alert_status NOT NULL DEFAULT 'ACTIVE',
    acknowledged_by UUID                REFERENCES users(id),
    acknowledged_at TIMESTAMP,
    created_at      TIMESTAMP           NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_budget_alerts_tenant_id ON budget_alerts(tenant_id);
CREATE INDEX idx_budget_alerts_dept_id ON budget_alerts(department_id);
CREATE INDEX idx_budget_alerts_status ON budget_alerts(status);
CREATE INDEX idx_budget_alerts_created_at ON budget_alerts(created_at DESC);

-- Prevent duplicate alerts at same threshold for the same period
CREATE UNIQUE INDEX idx_budget_alerts_unique_threshold
    ON budget_alerts(department_id, threshold, DATE_TRUNC('month', created_at))
    WHERE status = 'ACTIVE';

-- ============================================================
-- TRIGGERS: updated_at auto-update
-- ============================================================

CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ language 'plpgsql';

CREATE TRIGGER update_tenants_updated_at
    BEFORE UPDATE ON tenants
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_departments_updated_at
    BEFORE UPDATE ON departments
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_roles_updated_at
    BEFORE UPDATE ON roles
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_users_updated_at
    BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_api_keys_updated_at
    BEFORE UPDATE ON api_keys
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_policies_updated_at
    BEFORE UPDATE ON policies
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

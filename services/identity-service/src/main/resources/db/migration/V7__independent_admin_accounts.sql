CREATE TABLE societycrave_admin_accounts (
    id UUID PRIMARY KEY,
    username_normalized VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    admin_role VARCHAR(32) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    credential_version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    last_successful_login_at TIMESTAMPTZ,
    CONSTRAINT uk_sc_admin_username UNIQUE (username_normalized),
    CONSTRAINT ck_sc_admin_role CHECK (admin_role IN ('ADMIN', 'MARKETPLACE_ADMIN')),
    CONSTRAINT ck_sc_admin_credential_version CHECK (credential_version >= 0)
);

CREATE INDEX idx_sc_admin_accounts_role_active
    ON societycrave_admin_accounts (admin_role, active);

CREATE UNIQUE INDEX uq_sc_single_super_admin
    ON societycrave_admin_accounts (admin_role)
    WHERE admin_role = 'ADMIN';

CREATE TABLE societycrave_admin_account_audit (
    id UUID PRIMARY KEY,
    actor_admin_id UUID,
    actor_username VARCHAR(64),
    action VARCHAR(64) NOT NULL,
    target_username VARCHAR(64),
    outcome VARCHAR(24) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_sc_admin_audit_outcome CHECK (outcome IN ('SUCCESS', 'FAILURE', 'DENIED'))
);

CREATE INDEX idx_sc_admin_account_audit_created
    ON societycrave_admin_account_audit (created_at DESC);

CREATE TABLE societycrave_admin_sessions (
    session_id UUID PRIMARY KEY,
    admin_account_id UUID NOT NULL REFERENCES societycrave_admin_accounts(id),
    credential_version INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT ck_sc_admin_session_dates CHECK (expires_at > created_at)
);

CREATE INDEX idx_sc_admin_sessions_account_active
    ON societycrave_admin_sessions (admin_account_id, credential_version, expires_at);

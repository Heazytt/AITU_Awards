CREATE TABLE users (
    id UUID PRIMARY KEY,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE,
    deleted_at TIMESTAMP(6) WITH TIME ZONE,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    microsoft_tenant_id UUID,
    microsoft_object_id UUID,
    display_name VARCHAR(255) NOT NULL,
    email VARCHAR(320),
    blocked BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT uk_users_microsoft_identity
        UNIQUE (microsoft_tenant_id, microsoft_object_id),
    CONSTRAINT ck_users_microsoft_identity_pair
        CHECK ((microsoft_tenant_id IS NULL) = (microsoft_object_id IS NULL))
);

CREATE UNIQUE INDEX uk_users_email_ci ON users (lower(email)) WHERE email IS NOT NULL;

CREATE TABLE user_roles (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    role VARCHAR(32) NOT NULL,
    competition_id UUID,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by UUID,
    CONSTRAINT ck_user_roles_role CHECK (role IN ('ADMIN', 'EXPERT', 'PARTICIPANT')),
    CONSTRAINT uk_user_roles_context UNIQUE (user_id, role, competition_id)
);

CREATE UNIQUE INDEX uk_user_roles_global
    ON user_roles (user_id, role) WHERE competition_id IS NULL;

CREATE TABLE user_audit_logs (
    id UUID PRIMARY KEY,
    actor_user_id UUID,
    target_user_id UUID NOT NULL,
    previous_role VARCHAR(32),
    new_role VARCHAR(32),
    previous_enabled BOOLEAN,
    new_enabled BOOLEAN,
    occurred_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    action VARCHAR(32),
    competition_id UUID,
    CONSTRAINT ck_user_audit_logs_action CHECK (action IN ('ROLE_GRANTED', 'ROLE_REVOKED'))
);

CREATE INDEX ix_user_audit_logs_target_occurred_at
    ON user_audit_logs (target_user_id, occurred_at);

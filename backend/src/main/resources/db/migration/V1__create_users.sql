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
    role VARCHAR(32) NOT NULL DEFAULT 'PARTICIPANT',
    blocked BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT uk_users_microsoft_identity
        UNIQUE (microsoft_tenant_id, microsoft_object_id),
    CONSTRAINT ck_users_microsoft_identity_pair
        CHECK ((microsoft_tenant_id IS NULL) = (microsoft_object_id IS NULL)),
    CONSTRAINT ck_users_role
        CHECK (role IN ('ADMIN', 'EXPERT', 'PARTICIPANT'))
);

CREATE UNIQUE INDEX uk_users_email_ci ON users (lower(email)) WHERE email IS NOT NULL;

CREATE TABLE user_audit_logs (
    id UUID PRIMARY KEY,
    actor_user_id UUID,
    target_user_id UUID NOT NULL,
    previous_role VARCHAR(32),
    new_role VARCHAR(32),
    previous_enabled BOOLEAN,
    new_enabled BOOLEAN,
    occurred_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_user_audit_logs_target_occurred_at
    ON user_audit_logs (target_user_id, occurred_at);

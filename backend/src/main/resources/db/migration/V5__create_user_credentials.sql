CREATE TABLE user_credentials (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    password_hash VARCHAR(255) NOT NULL,
    must_change_password BOOLEAN NOT NULL,
    password_changed_at TIMESTAMPTZ NOT NULL,
    temporary_password_expires_at TIMESTAMPTZ,
    credential_version BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    CONSTRAINT uk_user_credentials_user UNIQUE (user_id),
    CONSTRAINT ck_user_credentials_version CHECK (credential_version >= 1),
    CONSTRAINT ck_user_credentials_temporary_password CHECK (
        (must_change_password = (temporary_password_expires_at IS NOT NULL)) AND
        (temporary_password_expires_at IS NULL OR temporary_password_expires_at > password_changed_at)
    )
);

ALTER TABLE user_audit_logs DROP CONSTRAINT ck_user_audit_logs_action;
ALTER TABLE user_audit_logs ADD CONSTRAINT ck_user_audit_logs_action
    CHECK (action IN ('ROLE_GRANTED', 'ROLE_REVOKED', 'CREDENTIALS_CREATED', 'PASSWORD_RESET',
                      'PASSWORD_CHANGED', 'MICROSOFT_LINKED'));

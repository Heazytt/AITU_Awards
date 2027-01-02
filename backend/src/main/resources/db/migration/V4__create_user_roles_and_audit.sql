CREATE TABLE user_roles (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    role VARCHAR(32) NOT NULL,
    competition_id UUID REFERENCES competitions(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL,
    created_by UUID REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT ck_user_roles_role CHECK (role IN ('ADMIN', 'EXPERT', 'PARTICIPANT')),
    CONSTRAINT uk_user_roles_context UNIQUE (user_id, role, competition_id)
);

CREATE UNIQUE INDEX uk_user_roles_global
    ON user_roles (user_id, role) WHERE competition_id IS NULL;
CREATE INDEX ix_user_roles_competition ON user_roles (competition_id);
CREATE INDEX ix_user_roles_created_by ON user_roles (created_by);

CREATE TABLE user_audit_logs (
    id UUID PRIMARY KEY,
    actor_user_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    target_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    previous_role VARCHAR(32),
    new_role VARCHAR(32),
    previous_enabled BOOLEAN,
    new_enabled BOOLEAN,
    occurred_at TIMESTAMPTZ NOT NULL,
    action VARCHAR(32),
    competition_id UUID REFERENCES competitions(id) ON DELETE RESTRICT,
    CONSTRAINT ck_user_audit_logs_action CHECK (action IN ('ROLE_GRANTED', 'ROLE_REVOKED'))
);

CREATE INDEX ix_user_audit_logs_target_occurred_at
    ON user_audit_logs (target_user_id, occurred_at);
CREATE INDEX ix_user_audit_logs_actor ON user_audit_logs (actor_user_id);
CREATE INDEX ix_user_audit_logs_competition ON user_audit_logs (competition_id);

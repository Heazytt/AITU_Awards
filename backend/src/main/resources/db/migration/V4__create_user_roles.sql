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

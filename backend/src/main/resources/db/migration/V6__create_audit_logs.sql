CREATE TABLE audit_logs (
    id UUID PRIMARY KEY,
    occurred_at TIMESTAMPTZ NOT NULL,
    actor_user_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    actor_name VARCHAR(255),
    action VARCHAR(64) NOT NULL,
    entity_type VARCHAR(64) NOT NULL,
    entity_id UUID NOT NULL,
    competition_id UUID REFERENCES competitions(id) ON DELETE RESTRICT,
    old_value JSONB,
    new_value JSONB,
    reason TEXT,
    ip_address VARCHAR(45),
    correlation_id UUID
);

CREATE INDEX ix_audit_logs_entity ON audit_logs (entity_type, entity_id, occurred_at DESC, id DESC);
CREATE INDEX ix_audit_logs_actor ON audit_logs (actor_user_id, occurred_at DESC, id DESC);
CREATE INDEX ix_audit_logs_competition ON audit_logs (competition_id, occurred_at DESC, id DESC);
CREATE INDEX ix_audit_logs_occurred_at ON audit_logs (occurred_at DESC, id DESC);
CREATE INDEX ix_audit_logs_correlation ON audit_logs (correlation_id) WHERE correlation_id IS NOT NULL;

CREATE FUNCTION reject_audit_log_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only. % is forbidden.', TG_OP
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER audit_logs_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION reject_audit_log_mutation();

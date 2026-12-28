CREATE TABLE dictionaries (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    type VARCHAR(64) NOT NULL,
    code VARCHAR(100) NOT NULL,
    title JSONB NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uk_dictionaries_type_code UNIQUE (type, code),
    CONSTRAINT ck_dictionaries_type CHECK (type IN ('NOMINATION', 'POSITION'))
);

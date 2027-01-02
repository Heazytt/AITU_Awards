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

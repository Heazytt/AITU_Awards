ALTER TABLE nominations
    ADD CONSTRAINT uk_nominations_id_competition UNIQUE (id, competition_id);

ALTER TABLE rule_sets
    ADD CONSTRAINT uk_rule_sets_id_competition UNIQUE (id, competition_id);

CREATE TABLE applicant_profiles (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    full_name VARCHAR(255),
    birth_date DATE,
    phone VARCHAR(32),
    corporate_email VARCHAR(320),
    department VARCHAR(255),
    position_id UUID REFERENCES dictionaries(id) ON DELETE RESTRICT,
    position_appointed_at DATE,
    employment_type VARCHAR(32),
    aitu_tenure_started_at DATE,
    education JSONB,
    academic_degree VARCHAR(255),
    academic_title VARCHAR(255),
    taught_disciplines JSONB,
    awards JSONB,
    CONSTRAINT uk_applicant_profiles_user UNIQUE (user_id),
    CONSTRAINT ck_applicant_profiles_employment_type CHECK (employment_type IN ('FULL_TIME', 'PART_TIME'))
);

CREATE INDEX ix_applicant_profiles_position ON applicant_profiles (position_id);

CREATE TABLE applications (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    applicant_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    competition_id UUID NOT NULL REFERENCES competitions(id) ON DELETE RESTRICT,
    nomination_id UUID NOT NULL,
    rule_set_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    submitted_at TIMESTAMPTZ,
    returned_reason TEXT,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_applications_nomination_competition FOREIGN KEY (nomination_id, competition_id)
        REFERENCES nominations (id, competition_id) ON DELETE RESTRICT,
    CONSTRAINT fk_applications_rule_set_competition FOREIGN KEY (rule_set_id, competition_id)
        REFERENCES rule_sets (id, competition_id) ON DELETE RESTRICT,
    CONSTRAINT ck_applications_status CHECK (status IN (
        'DRAFT', 'SUBMITTED', 'COMPLETENESS_CHECK', 'RETURNED_FOR_REVISION', 'ELIGIBLE', 'UNDER_EXPERT_REVIEW',
        'CLARIFICATION_REQUESTED', 'EXPERT_REVIEW_COMPLETED', 'SUBMITTED_TO_COMMISSION', 'PRELIMINARY_RESULT',
        'APPEAL', 'FINALIZED'
    ))
);

CREATE UNIQUE INDEX uk_applications_active_applicant_competition
    ON applications (applicant_id, competition_id) WHERE deleted = FALSE;

CREATE INDEX ix_applications_applicant ON applications (applicant_id);
CREATE INDEX ix_applications_competition_status ON applications (competition_id, status);
CREATE INDEX ix_applications_nomination_competition ON applications (nomination_id, competition_id);
CREATE INDEX ix_applications_rule_set_competition ON applications (rule_set_id, competition_id);

CREATE TABLE application_profile_snapshots (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    application_id UUID NOT NULL REFERENCES applications(id) ON DELETE RESTRICT,
    data JSONB NOT NULL,
    captured_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_application_profile_snapshots_application UNIQUE (application_id)
);

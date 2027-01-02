CREATE TABLE competitions (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    title JSONB NOT NULL,
    start_year INTEGER NOT NULL,
    end_year INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    copied_from_id UUID REFERENCES competitions(id) ON DELETE RESTRICT,
    CONSTRAINT ck_competitions_years CHECK (end_year >= start_year),
    CONSTRAINT ck_competitions_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT ck_competitions_copied_from CHECK (copied_from_id <> id)
);

CREATE INDEX ix_competitions_copied_from ON competitions (copied_from_id);

CREATE TABLE competition_stages (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    competition_id UUID NOT NULL REFERENCES competitions(id) ON DELETE RESTRICT,
    stage_type VARCHAR(64) NOT NULL,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_competition_stages_type UNIQUE (competition_id, stage_type),
    CONSTRAINT ck_competition_stages_dates CHECK (ends_at > starts_at),
    CONSTRAINT ck_competition_stages_type CHECK (stage_type IN (
        'SUBMISSION', 'COMPLETENESS_CHECK', 'EXPERT_REVIEW', 'COMMISSION', 'APPEAL', 'PUBLICATION'
    ))
);

CREATE TABLE nominations (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    competition_id UUID NOT NULL REFERENCES competitions(id) ON DELETE RESTRICT,
    dictionary_id UUID NOT NULL REFERENCES dictionaries(id) ON DELETE RESTRICT,
    title JSONB NOT NULL,
    description JSONB,
    passing_score NUMERIC(5,2) NOT NULL,
    requires_application BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT ck_nominations_passing_score CHECK (passing_score >= 0)
);

CREATE UNIQUE INDEX uk_nominations_active_dictionary
    ON nominations (competition_id, dictionary_id) WHERE deleted = FALSE;
CREATE INDEX ix_nominations_competition ON nominations (competition_id);
CREATE INDEX ix_nominations_dictionary ON nominations (dictionary_id);

CREATE TABLE eligibility_rules (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    nomination_id UUID NOT NULL REFERENCES nominations(id) ON DELETE RESTRICT,
    rule_type VARCHAR(64) NOT NULL,
    params JSONB NOT NULL,
    description JSONB,
    sort_order INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT ck_eligibility_rules_type CHECK (rule_type IN (
        'FULL_TIME', 'MIN_TENURE_YEARS', 'MAX_TENURE_YEARS', 'ALLOWED_POSITIONS',
        'NO_DISCIPLINARY_ACTION', 'MIN_SURVEY_SCORE', 'PREVIOUS_AWARD_RESTRICTION', 'POSITION_TENURE'
    ))
);

CREATE INDEX ix_eligibility_rules_nomination_order ON eligibility_rules (nomination_id, sort_order);

CREATE TABLE rule_sets (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    competition_id UUID NOT NULL REFERENCES competitions(id) ON DELETE RESTRICT,
    version_number INTEGER NOT NULL,
    eligible_start_year INTEGER NOT NULL,
    eligible_end_year INTEGER NOT NULL,
    published_at TIMESTAMPTZ,
    CONSTRAINT uk_rule_sets_version UNIQUE (competition_id, version_number),
    CONSTRAINT ck_rule_sets_version CHECK (version_number > 0),
    CONSTRAINT ck_rule_sets_years CHECK (eligible_end_year >= eligible_start_year)
);

CREATE TABLE criterion_blocks (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    rule_set_id UUID NOT NULL REFERENCES rule_sets(id) ON DELETE RESTRICT,
    code VARCHAR(32) NOT NULL,
    title JSONB NOT NULL,
    max_score NUMERIC(5,2) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uk_criterion_blocks_code UNIQUE (rule_set_id, code),
    CONSTRAINT ck_criterion_blocks_max_score CHECK (max_score >= 0)
);

CREATE TABLE criteria (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ,
    block_id UUID NOT NULL REFERENCES criterion_blocks(id) ON DELETE RESTRICT,
    parent_id UUID,
    code VARCHAR(64) NOT NULL,
    title JSONB NOT NULL,
    scoring_type VARCHAR(32) NOT NULL,
    score NUMERIC(5,2),
    max_score NUMERIC(5,2),
    max_count INTEGER,
    evidence_required BOOLEAN NOT NULL DEFAULT FALSE,
    confirmation_source VARCHAR(64),
    sort_order INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uk_criteria_code UNIQUE (block_id, code),
    CONSTRAINT uk_criteria_id_block UNIQUE (id, block_id),
    CONSTRAINT fk_criteria_parent_block FOREIGN KEY (parent_id, block_id)
        REFERENCES criteria (id, block_id) ON DELETE RESTRICT,
    CONSTRAINT ck_criteria_parent CHECK (parent_id <> id),
    CONSTRAINT ck_criteria_scoring_type CHECK (scoring_type IN ('SUM', 'MAX', 'SINGLE_CHOICE', 'FIXED', 'MANUAL')),
    CONSTRAINT ck_criteria_confirmation_source CHECK (
        confirmation_source IN ('NOMINEE', 'SOCIOLOGIST', 'REGISTRAR', 'UMO', 'SCHOOL_DIRECTOR')
    ),
    CONSTRAINT ck_criteria_score CHECK (score >= 0),
    CONSTRAINT ck_criteria_max_score CHECK (max_score >= 0),
    CONSTRAINT ck_criteria_max_count CHECK (max_count > 0)
);

CREATE INDEX ix_criteria_parent_block ON criteria (parent_id, block_id);

CREATE TABLE criterion_nominations (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    criterion_id UUID NOT NULL REFERENCES criteria(id) ON DELETE RESTRICT,
    nomination_id UUID NOT NULL REFERENCES nominations(id) ON DELETE RESTRICT,
    CONSTRAINT uk_criterion_nominations_pair UNIQUE (criterion_id, nomination_id)
);

CREATE INDEX ix_criterion_nominations_nomination ON criterion_nominations (nomination_id);

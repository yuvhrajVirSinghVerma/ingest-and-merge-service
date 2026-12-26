-- Every business key starts with tenant_id, so two tenants can hold the same member_key
-- without ever sharing a row.

CREATE TABLE tenants (
    tenant_id   text PRIMARY KEY,
    created_at  timestamptz NOT NULL
);

CREATE TABLE ingest_runs (
    run_id          uuid        PRIMARY KEY,
    tenant_id       text        NOT NULL REFERENCES tenants,
    source          text        NOT NULL,
    feed            text        NOT NULL,
    status          text        NOT NULL,
    received        int         NOT NULL,
    new_events      int         NOT NULL,
    duplicates      int         NOT NULL,
    rejected        int         NOT NULL,
    members_changed int         NOT NULL,
    unknown_fields  text        NOT NULL,
    error_code      text,
    started_at      timestamptz NOT NULL,
    finished_at     timestamptz
);
CREATE INDEX ingest_runs_recent ON ingest_runs (tenant_id, started_at DESC);

-- Append-only ledger of accepted source records. Golden records can be rebuilt from it.
-- event_date is in the key so that a value going A -> B -> A keeps all three events.
CREATE TABLE raw_events (
    event_id      bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tenant_id     text        NOT NULL REFERENCES tenants,
    source        text        NOT NULL,
    feed          text        NOT NULL,
    member_key    text        NOT NULL,
    event_date    date        NOT NULL,
    content_hash  text        NOT NULL,
    payload       jsonb       NOT NULL,
    first_run_id  uuid        NOT NULL,
    received_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT raw_events_unique UNIQUE (tenant_id, source, feed, member_key, event_date, content_hash)
);
CREATE INDEX raw_events_member ON raw_events (tenant_id, member_key);

CREATE TABLE dead_letters (
    dead_letter_id bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tenant_id      text        NOT NULL REFERENCES tenants,
    source         text        NOT NULL,
    feed           text        NOT NULL,
    context_date   text        NOT NULL,
    payload_hash   text        NOT NULL,
    reason         text        NOT NULL,
    field          text,
    payload        jsonb       NOT NULL,
    last_run_id    uuid        NOT NULL,
    seen_count     int         NOT NULL DEFAULT 1,
    first_seen_at  timestamptz NOT NULL DEFAULT now(),
    last_seen_at   timestamptz NOT NULL DEFAULT now(),
    resolved_at    timestamptz,
    CONSTRAINT dead_letters_unique UNIQUE (tenant_id, source, feed, context_date, payload_hash)
);

CREATE TABLE golden_members (
    tenant_id             text        NOT NULL REFERENCES tenants,
    member_key            text        NOT NULL,
    first_name            text        NOT NULL,
    last_name             text        NOT NULL,
    sex                   text,
    birth_year            int,
    preferred_language    text,
    phone                 text,
    phone_changed_on      date,
    care_manager          text,
    risk_level            text        NOT NULL,
    last_contact_at       timestamptz,
    last_contact_outcome  text,
    phone_allowed         boolean     NOT NULL,
    sms_allowed           boolean     NOT NULL,
    do_not_contact        boolean     NOT NULL,
    deceased_date         date,
    needs_review          boolean     NOT NULL,
    issues                text        NOT NULL,
    snapshot_date         date        NOT NULL,
    fingerprint           text        NOT NULL,
    updated_at            timestamptz NOT NULL,
    version               int         NOT NULL,
    PRIMARY KEY (tenant_id, member_key)
);
CREATE INDEX golden_members_care_manager ON golden_members (tenant_id, care_manager, member_key);

CREATE TABLE member_gaps (
    tenant_id      text NOT NULL,
    member_key     text NOT NULL,
    measure        text NOT NULL,
    status         text NOT NULL CHECK (status IN ('OPEN', 'CLOSED')),
    evidence       text NOT NULL,
    evidence_date  date NOT NULL,
    PRIMARY KEY (tenant_id, member_key, measure),
    FOREIGN KEY (tenant_id, member_key) REFERENCES golden_members
);

-- Call results are events. They never change source data.
CREATE TABLE contact_outcomes (
    outcome_id       uuid        PRIMARY KEY,
    tenant_id        text        NOT NULL,
    member_key       text        NOT NULL,
    outcome          text        NOT NULL,
    occurred_at      timestamptz NOT NULL,
    recorded_at      timestamptz NOT NULL,
    idempotency_key  text        NOT NULL,
    request_hash     text        NOT NULL,
    CONSTRAINT contact_outcomes_unique UNIQUE (tenant_id, idempotency_key),
    FOREIGN KEY (tenant_id, member_key) REFERENCES golden_members
);
CREATE INDEX contact_outcomes_member ON contact_outcomes (tenant_id, member_key, occurred_at DESC);

-- Read model: priority is worked out on write, so reading the worklist is an index scan.
CREATE TABLE worklist_entries (
    tenant_id             text        NOT NULL,
    member_key            text        NOT NULL,
    status                text        NOT NULL,
    status_reason         text,
    score                 int         NOT NULL,
    reasons               text        NOT NULL,
    care_manager          text,
    last_contact_at       timestamptz,
    last_contact_outcome  text,
    as_of                 date        NOT NULL,
    policy_version        text        NOT NULL,
    version               int         NOT NULL,
    PRIMARY KEY (tenant_id, member_key),
    FOREIGN KEY (tenant_id, member_key) REFERENCES golden_members
);
CREATE INDEX worklist_rank ON worklist_entries
    (tenant_id, status, score DESC, last_contact_at ASC NULLS FIRST, member_key);
CREATE INDEX worklist_rank_by_manager ON worklist_entries
    (tenant_id, care_manager, status, score DESC, last_contact_at ASC NULLS FIRST, member_key);

CREATE SEQUENCE audit_logs_seq INCREMENT BY 50;
CREATE TABLE audit_logs (
    audit_id    bigint      PRIMARY KEY,
    tenant_id   text        NOT NULL REFERENCES tenants,
    member_key  text        NOT NULL,
    action      text        NOT NULL,
    detail      text        NOT NULL,
    created_at  timestamptz NOT NULL
);
CREATE INDEX audit_logs_member ON audit_logs (tenant_id, member_key, created_at DESC);

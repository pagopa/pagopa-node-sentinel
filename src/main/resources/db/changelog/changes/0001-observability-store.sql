--liquibase formatted sql

-- Baseline of the observability store (02-observability-store). Only tables, indexes and the
-- pg_partman registration of the partitioned tables: schema, role, grants, extensions and the
-- pg_cron maintenance job belong to the platform pipeline. Timestamps are UTC instants.
-- Each changeset runs in one transaction, so a table is never left created but unregistered.

-- changeset pagopa:0001-01-payment
CREATE SEQUENCE observability.payment_seq INCREMENT BY 50;
CREATE TABLE observability.payment (
    id                  bigint      NOT NULL,
    pa_fiscal_code      varchar(11) NOT NULL,
    notice_number       varchar(18) NOT NULL,
    projection_revision bigint      NOT NULL,
    timeline_incomplete boolean     NOT NULL,
    current_state       varchar(32),
    first_seen_at       timestamptz NOT NULL,
    CONSTRAINT payment_pk PRIMARY KEY (id),
    CONSTRAINT uk_payment_key UNIQUE (pa_fiscal_code, notice_number)
) WITH (fillfactor = 80);
CREATE INDEX idx_payment_first_seen ON observability.payment (first_seen_at);

-- changeset pagopa:0001-02-attempt
CREATE SEQUENCE observability.attempt_seq INCREMENT BY 50;
CREATE TABLE observability.attempt (
    id                    bigint       NOT NULL,
    payment_id            bigint       NOT NULL,
    attempt_id            varchar(64)  NOT NULL,
    payment_token         varchar(128),
    service_identifier    varchar(64),
    psp                   varchar(64),
    stazione              varchar(64),
    canale                varchar(64),
    attempt_started_at    timestamptz,
    start_timestamp_basis varchar(16)  NOT NULL,
    first_seen_at         timestamptz  NOT NULL,
    expires_at            timestamptz  NOT NULL,
    timeline_incomplete   boolean      NOT NULL,
    current_state         varchar(32)  NOT NULL,
    CONSTRAINT attempt_pk PRIMARY KEY (id),
    CONSTRAINT uk_attempt_id UNIQUE (attempt_id),
    CONSTRAINT fk_attempt_payment FOREIGN KEY (payment_id)
        REFERENCES observability.payment (id) ON DELETE CASCADE
) WITH (fillfactor = 80);
CREATE INDEX idx_attempt_payment    ON observability.attempt (payment_id);
CREATE INDEX idx_attempt_token      ON observability.attempt (payment_token);
CREATE INDEX idx_attempt_psp        ON observability.attempt (psp);
CREATE INDEX idx_attempt_canale     ON observability.attempt (canale);
CREATE INDEX idx_attempt_stazione   ON observability.attempt (stazione);
CREATE INDEX idx_attempt_expires    ON observability.attempt (expires_at);
CREATE INDEX idx_attempt_started_at ON observability.attempt (attempt_started_at);

-- changeset pagopa:0001-03-recipient
CREATE SEQUENCE observability.recipient_seq INCREMENT BY 50;
CREATE TABLE observability.recipient (
    id                  bigint      NOT NULL,
    payment_id          bigint      NOT NULL,
    recipient_id        varchar(32) NOT NULL,
    stazione_recipient  varchar(64),
    first_seen_at       timestamptz NOT NULL,
    expires_at          timestamptz NOT NULL,
    timeline_incomplete boolean     NOT NULL,
    current_state       varchar(32),
    CONSTRAINT recipient_pk PRIMARY KEY (id),
    CONSTRAINT uk_recipient_id UNIQUE (recipient_id),
    CONSTRAINT fk_recipient_payment FOREIGN KEY (payment_id)
        REFERENCES observability.payment (id) ON DELETE CASCADE
) WITH (fillfactor = 80);
CREATE INDEX idx_recipient_payment ON observability.recipient (payment_id);
CREATE INDEX idx_recipient_station ON observability.recipient (stazione_recipient);
CREATE INDEX idx_recipient_expires ON observability.recipient (expires_at);

-- changeset pagopa:0001-04-payment-transition
CREATE SEQUENCE observability.payment_transition_seq INCREMENT BY 50;
CREATE TABLE observability.payment_transition (
    id                  bigint       NOT NULL,
    payment_id          bigint       NOT NULL,
    state               varchar(32)  NOT NULL,
    transition_at       timestamptz,
    timestamp_basis     varchar(16)  NOT NULL,
    application_trigger varchar(512),
    recorded_at         timestamptz  NOT NULL,
    CONSTRAINT payment_transition_pk PRIMARY KEY (id, recorded_at)
) PARTITION BY RANGE (recorded_at);
CREATE INDEX idx_payment_transition_payment ON observability.payment_transition (payment_id);
CREATE INDEX idx_payment_transition_at      ON observability.payment_transition (transition_at, payment_id);
SET LOCAL TIME ZONE 'UTC';
SELECT partman.create_parent(
    p_parent_table := 'observability.payment_transition', p_control := 'recorded_at',
    p_interval := '1 day', p_premake := 7, p_default_table := false);
UPDATE partman.part_config SET retention = '61 days', retention_keep_table = false
 WHERE parent_table = 'observability.payment_transition';

-- changeset pagopa:0001-05-attempt-transition
CREATE SEQUENCE observability.attempt_transition_seq INCREMENT BY 50;
CREATE TABLE observability.attempt_transition (
    id                  bigint       NOT NULL,
    attempt_id          bigint       NOT NULL,
    state               varchar(32)  NOT NULL,
    transition_at       timestamptz,
    timestamp_basis     varchar(16)  NOT NULL,
    application_trigger varchar(512),
    recorded_at         timestamptz  NOT NULL,
    CONSTRAINT attempt_transition_pk PRIMARY KEY (id, recorded_at)
) PARTITION BY RANGE (recorded_at);
CREATE INDEX idx_attempt_transition_attempt ON observability.attempt_transition (attempt_id);
CREATE INDEX idx_attempt_transition_at      ON observability.attempt_transition (transition_at, attempt_id);
SET LOCAL TIME ZONE 'UTC';
SELECT partman.create_parent(
    p_parent_table := 'observability.attempt_transition', p_control := 'recorded_at',
    p_interval := '1 day', p_premake := 7, p_default_table := false);
UPDATE partman.part_config SET retention = '61 days', retention_keep_table = false
 WHERE parent_table = 'observability.attempt_transition';

-- changeset pagopa:0001-06-recipient-transition
CREATE SEQUENCE observability.recipient_transition_seq INCREMENT BY 50;
CREATE TABLE observability.recipient_transition (
    id                  bigint       NOT NULL,
    recipient_id        bigint       NOT NULL,
    state               varchar(32)  NOT NULL,
    transition_at       timestamptz,
    timestamp_basis     varchar(16)  NOT NULL,
    application_trigger varchar(512),
    recorded_at         timestamptz  NOT NULL,
    CONSTRAINT recipient_transition_pk PRIMARY KEY (id, recorded_at)
) PARTITION BY RANGE (recorded_at);
CREATE INDEX idx_recipient_transition_recipient ON observability.recipient_transition (recipient_id);
CREATE INDEX idx_recipient_transition_at        ON observability.recipient_transition (transition_at, recipient_id);
SET LOCAL TIME ZONE 'UTC';
SELECT partman.create_parent(
    p_parent_table := 'observability.recipient_transition', p_control := 'recorded_at',
    p_interval := '1 day', p_premake := 7, p_default_table := false);
UPDATE partman.part_config SET retention = '61 days', retention_keep_table = false
 WHERE parent_table = 'observability.recipient_transition';

-- changeset pagopa:0001-07-ingestion-inbox
CREATE TABLE observability.ingestion_inbox (
    enqueued_at     timestamptz  NOT NULL,
    dedup_key       varchar(128) NOT NULL,
    event_hub       varchar(512),
    partition_id    varchar(32),
    sequence_number bigint,
    outcome         varchar(16)  NOT NULL,
    processed_at    timestamptz  NOT NULL,
    CONSTRAINT ingestion_inbox_pk PRIMARY KEY (enqueued_at, dedup_key)
) PARTITION BY RANGE (enqueued_at);
SET LOCAL TIME ZONE 'UTC';
SELECT partman.create_parent(
    p_parent_table := 'observability.ingestion_inbox', p_control := 'enqueued_at',
    p_interval := '1 day', p_premake := 7, p_default_table := false);
UPDATE partman.part_config SET retention = '7 days', retention_keep_table = false
 WHERE parent_table = 'observability.ingestion_inbox';

-- changeset pagopa:0001-08-ingestion-anomaly
CREATE SEQUENCE observability.ingestion_anomaly_seq INCREMENT BY 50;
CREATE TABLE observability.ingestion_anomaly (
    id             bigint       NOT NULL,
    type           varchar(32)  NOT NULL,
    unique_id      varchar(128),
    pa_fiscal_code varchar(11),
    notice_number  varchar(18),
    payment_token  varchar(128),
    detail         varchar(512),
    recorded_at    timestamptz  NOT NULL,
    CONSTRAINT ingestion_anomaly_pk PRIMARY KEY (id)
);
CREATE INDEX idx_anomaly_recorded ON observability.ingestion_anomaly (recorded_at);
CREATE INDEX idx_anomaly_key      ON observability.ingestion_anomaly (pa_fiscal_code, notice_number);


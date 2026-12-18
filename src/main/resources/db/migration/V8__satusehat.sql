ALTER TABLE m_facility
    ADD COLUMN satusehat_client_id               varchar(200),
    ADD COLUMN satusehat_client_secret_encrypted text;

ALTER TABLE m_department ADD COLUMN satusehat_location_id varchar(100);
ALTER TABLE t_encounter ADD COLUMN satusehat_id varchar(100);
ALTER TABLE t_diagnosis ADD COLUMN satusehat_id varchar(100);

CREATE TABLE t_outbox_event (
    id              uuid PRIMARY KEY,
    facility_id     uuid        NOT NULL REFERENCES m_facility (id),
    type            varchar(40) NOT NULL,
    aggregate_id    uuid        NOT NULL,
    payload         text,
    status          varchar(10) NOT NULL,
    attempts        integer     NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL,
    last_error      text,
    created_at      timestamptz,
    updated_at      timestamptz,
    UNIQUE (type, aggregate_id)
);
CREATE INDEX idx_outbox_due ON t_outbox_event (next_attempt_at) WHERE status IN ('PENDING', 'FAILED');

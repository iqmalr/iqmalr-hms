CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE m_theatre (
    id          uuid PRIMARY KEY,
    facility_id uuid         NOT NULL REFERENCES m_facility (id),
    name        varchar(100) NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz,
    CONSTRAINT uq_theatre_name UNIQUE (facility_id, name)
);

CREATE TABLE t_surgery_booking (
    id          uuid PRIMARY KEY,
    facility_id uuid        NOT NULL REFERENCES m_facility (id),
    order_id    uuid        NOT NULL UNIQUE REFERENCES t_service_order (id),
    theatre_id  uuid        NOT NULL REFERENCES m_theatre (id),
    surgeon_id  uuid        NOT NULL REFERENCES m_practitioner (id),
    starts_at   timestamptz NOT NULL,
    ends_at     timestamptz NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz,
    CONSTRAINT ck_surgery_booking_period CHECK (ends_at > starts_at),
    CONSTRAINT ex_surgery_theatre EXCLUDE USING gist (theatre_id WITH =, tstzrange(starts_at, ends_at) WITH &&),
    CONSTRAINT ex_surgery_surgeon EXCLUDE USING gist (surgeon_id WITH =, tstzrange(starts_at, ends_at) WITH &&)
);
CREATE INDEX idx_surgery_booking_start ON t_surgery_booking (facility_id, starts_at);

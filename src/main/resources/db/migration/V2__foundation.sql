CREATE TABLE m_user_role (
    user_id uuid        NOT NULL REFERENCES m_user_account (id),
    role    varchar(20) NOT NULL,
    PRIMARY KEY (user_id, role)
);

-- Before roles existed every account had full access, so existing accounts keep it.
INSERT INTO m_user_role (user_id, role)
SELECT id, 'ADMIN' FROM m_user_account;

CREATE TABLE m_facility (
    id                        uuid PRIMARY KEY,
    name                      varchar(150) NOT NULL,
    address                   varchar(500),
    satusehat_organization_id varchar(100),
    created_at                timestamptz,
    updated_at                timestamptz
);

CREATE TABLE m_user_facility (
    user_id     uuid NOT NULL REFERENCES m_user_account (id),
    facility_id uuid NOT NULL REFERENCES m_facility (id),
    PRIMARY KEY (user_id, facility_id)
);

CREATE TABLE t_audit_log (
    id          uuid PRIMARY KEY,
    facility_id uuid,
    user_id     uuid,
    username    varchar(50),
    action      varchar(10)  NOT NULL,
    entity_type varchar(80)  NOT NULL,
    entity_id   varchar(64),
    patient_id  uuid,
    ip          varchar(64),
    created_at  timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_log_facility_time ON t_audit_log (facility_id, created_at DESC);

CREATE FUNCTION reject_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION '% is append-only', TG_TABLE_NAME;
END
$$ LANGUAGE plpgsql;

CREATE TRIGGER t_audit_log_append_only
    BEFORE UPDATE OR DELETE ON t_audit_log
    FOR EACH ROW EXECUTE FUNCTION reject_change();

CREATE TABLE m_department (
    id          uuid PRIMARY KEY,
    facility_id uuid         NOT NULL REFERENCES m_facility (id),
    name        varchar(100) NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz,
    deleted_at  timestamptz
);
CREATE UNIQUE INDEX uq_department_name ON m_department (facility_id, lower(name)) WHERE deleted_at IS NULL;

CREATE TABLE m_practitioner (
    id                        uuid PRIMARY KEY,
    name                      varchar(150) NOT NULL,
    type                      varchar(20)  NOT NULL,
    user_id                   uuid REFERENCES m_user_account (id),
    satusehat_practitioner_id varchar(100),
    created_at                timestamptz,
    updated_at                timestamptz,
    deleted_at                timestamptz
);
CREATE UNIQUE INDEX uq_practitioner_user ON m_practitioner (user_id) WHERE deleted_at IS NULL;

CREATE TABLE m_practice_schedule (
    id              uuid PRIMARY KEY,
    facility_id     uuid        NOT NULL REFERENCES m_facility (id),
    practitioner_id uuid        NOT NULL REFERENCES m_practitioner (id),
    department_id   uuid        NOT NULL REFERENCES m_department (id),
    day_of_week     varchar(10) NOT NULL,
    start_time      time        NOT NULL,
    end_time        time        NOT NULL,
    quota           integer     NOT NULL CHECK (quota > 0),
    created_at      timestamptz,
    updated_at      timestamptz,
    deleted_at      timestamptz,
    CHECK (start_time < end_time)
);
CREATE INDEX idx_schedule_practitioner_day ON m_practice_schedule (practitioner_id, day_of_week);

CREATE TABLE m_service (
    id          uuid PRIMARY KEY,
    facility_id uuid         NOT NULL REFERENCES m_facility (id),
    name        varchar(150) NOT NULL,
    category    varchar(20)  NOT NULL,
    price       bigint       NOT NULL CHECK (price >= 0),
    created_at  timestamptz,
    updated_at  timestamptz,
    deleted_at  timestamptz
);
CREATE UNIQUE INDEX uq_service_registration_fee ON m_service (facility_id)
    WHERE category = 'REGISTRATION' AND deleted_at IS NULL;

CREATE TABLE m_icd10 (
    code        varchar(10) PRIMARY KEY,
    description text NOT NULL
);

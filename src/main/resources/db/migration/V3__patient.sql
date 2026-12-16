CREATE TABLE m_patient (
    id            uuid PRIMARY KEY,
    mrn           varchar(20)  NOT NULL UNIQUE,
    nik_encrypted text,
    nik_hash      varchar(64) UNIQUE,
    full_name     varchar(150) NOT NULL,
    birth_date    date         NOT NULL,
    sex           varchar(10)  NOT NULL,
    address       varchar(500),
    phone         varchar(30),
    payer_type    varchar(10)  NOT NULL,
    bpjs_number   varchar(20),
    ihs_number    varchar(50),
    created_at    timestamptz,
    updated_at    timestamptz,
    deleted_at    timestamptz
);
CREATE INDEX idx_patient_name_birth ON m_patient (lower(full_name), birth_date);

CREATE TABLE m_patient_allergy (
    id             uuid PRIMARY KEY,
    patient_id     uuid NOT NULL REFERENCES m_patient (id),
    medicine_id    uuid,
    substance_text varchar(200),
    note           varchar(500),
    created_at     timestamptz,
    updated_at     timestamptz,
    CHECK (medicine_id IS NOT NULL OR substance_text IS NOT NULL)
);
CREATE INDEX idx_patient_allergy_patient ON m_patient_allergy (patient_id);

CREATE TABLE m_mrn_counter (
    id         integer PRIMARY KEY CHECK (id = 1),
    last_value bigint NOT NULL
);
INSERT INTO m_mrn_counter (id, last_value) VALUES (1, 0);

CREATE TABLE m_medicine (
    id         uuid PRIMARY KEY,
    name       varchar(200) NOT NULL,
    unit       varchar(30)  NOT NULL,
    kfa_code   varchar(30),
    created_at timestamptz,
    updated_at timestamptz,
    deleted_at timestamptz
);
CREATE INDEX idx_medicine_name ON m_medicine (lower(name));

ALTER TABLE m_patient_allergy
    ADD CONSTRAINT fk_patient_allergy_medicine FOREIGN KEY (medicine_id) REFERENCES m_medicine (id);

CREATE TABLE m_medicine_price (
    id          uuid PRIMARY KEY,
    facility_id uuid   NOT NULL REFERENCES m_facility (id),
    medicine_id uuid   NOT NULL REFERENCES m_medicine (id),
    price       bigint NOT NULL CHECK (price >= 0),
    created_at  timestamptz,
    updated_at  timestamptz,
    UNIQUE (facility_id, medicine_id)
);

CREATE TABLE t_stock_batch (
    id               uuid PRIMARY KEY,
    facility_id      uuid        NOT NULL REFERENCES m_facility (id),
    medicine_id      uuid        NOT NULL REFERENCES m_medicine (id),
    batch_number     varchar(50) NOT NULL,
    expiry_date      date        NOT NULL,
    quantity_on_hand integer     NOT NULL CHECK (quantity_on_hand >= 0),
    created_at       timestamptz,
    updated_at       timestamptz,
    UNIQUE (facility_id, medicine_id, batch_number)
);
CREATE INDEX idx_stock_batch_fefo ON t_stock_batch (facility_id, medicine_id, expiry_date, id);

CREATE TABLE t_stock_movement (
    id          uuid PRIMARY KEY,
    facility_id uuid        NOT NULL REFERENCES m_facility (id),
    batch_id    uuid        NOT NULL REFERENCES t_stock_batch (id),
    type        varchar(10) NOT NULL,
    quantity    integer     NOT NULL CHECK (quantity <> 0),
    reference   varchar(100),
    reason      varchar(500),
    user_id     uuid,
    created_at  timestamptz,
    updated_at  timestamptz
);
CREATE INDEX idx_stock_movement_batch ON t_stock_movement (batch_id, created_at);

CREATE TRIGGER t_stock_movement_append_only
    BEFORE UPDATE OR DELETE ON t_stock_movement
    FOR EACH ROW EXECUTE FUNCTION reject_change();

CREATE TABLE t_prescription (
    id            uuid PRIMARY KEY,
    facility_id   uuid NOT NULL REFERENCES m_facility (id),
    encounter_id  uuid NOT NULL UNIQUE REFERENCES t_encounter (id),
    prescriber_id uuid NOT NULL,
    dispensed_at  timestamptz,
    dispensed_by  uuid,
    created_at    timestamptz,
    updated_at    timestamptz
);

CREATE TABLE t_prescription_item (
    id                       uuid PRIMARY KEY,
    facility_id              uuid    NOT NULL REFERENCES m_facility (id),
    prescription_id          uuid    NOT NULL REFERENCES t_prescription (id),
    medicine_id              uuid    NOT NULL REFERENCES m_medicine (id),
    quantity                 integer NOT NULL CHECK (quantity > 0),
    instructions             varchar(500),
    compound_group           varchar(50),
    allergy_override_reason  varchar(500),
    created_at               timestamptz,
    updated_at               timestamptz
);
CREATE INDEX idx_prescription_item_prescription ON t_prescription_item (prescription_id);

CREATE TABLE t_dispense_item (
    id                   uuid PRIMARY KEY,
    facility_id          uuid    NOT NULL REFERENCES m_facility (id),
    prescription_item_id uuid    NOT NULL REFERENCES t_prescription_item (id),
    batch_id             uuid    NOT NULL REFERENCES t_stock_batch (id),
    quantity             integer NOT NULL CHECK (quantity > 0),
    created_at           timestamptz,
    updated_at           timestamptz
);
CREATE INDEX idx_dispense_item_prescription_item ON t_dispense_item (prescription_item_id);

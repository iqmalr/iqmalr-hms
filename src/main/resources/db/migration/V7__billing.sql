CREATE TABLE t_invoice (
    id             uuid PRIMARY KEY,
    facility_id    uuid        NOT NULL REFERENCES m_facility (id),
    encounter_id   uuid        NOT NULL UNIQUE REFERENCES t_encounter (id),
    patient_id     uuid        NOT NULL REFERENCES m_patient (id),
    invoice_number varchar(30) NOT NULL,
    status         varchar(20) NOT NULL,
    total_amount   bigint      NOT NULL CHECK (total_amount >= 0),
    paid_amount    bigint      NOT NULL DEFAULT 0 CHECK (paid_amount >= 0 AND paid_amount <= total_amount),
    created_at     timestamptz,
    updated_at     timestamptz,
    UNIQUE (facility_id, invoice_number)
);

CREATE TABLE t_invoice_item (
    id          uuid PRIMARY KEY,
    facility_id uuid         NOT NULL REFERENCES m_facility (id),
    invoice_id  uuid         NOT NULL REFERENCES t_invoice (id),
    type        varchar(20)  NOT NULL,
    source_id   uuid,
    description varchar(250) NOT NULL,
    quantity    integer      NOT NULL CHECK (quantity > 0),
    unit_price  bigint       NOT NULL CHECK (unit_price >= 0),
    amount      bigint       NOT NULL CHECK (amount >= 0),
    created_at  timestamptz,
    updated_at  timestamptz
);
CREATE INDEX idx_invoice_item_invoice ON t_invoice_item (invoice_id);

CREATE TRIGGER t_invoice_item_append_only
    BEFORE UPDATE OR DELETE ON t_invoice_item
    FOR EACH ROW EXECUTE FUNCTION reject_change();

CREATE TABLE t_payment (
    id          uuid PRIMARY KEY,
    facility_id uuid        NOT NULL REFERENCES m_facility (id),
    invoice_id  uuid        NOT NULL REFERENCES t_invoice (id),
    amount      bigint      NOT NULL CHECK (amount > 0),
    method      varchar(10) NOT NULL,
    reference   varchar(100),
    created_by  uuid,
    voided_at   timestamptz,
    voided_by   uuid,
    void_reason varchar(500),
    created_at  timestamptz,
    updated_at  timestamptz
);
CREATE INDEX idx_payment_invoice ON t_payment (invoice_id);
CREATE INDEX idx_payment_facility_time ON t_payment (facility_id, created_at);

CREATE FUNCTION allow_payment_void_only() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Payments are never deleted';
    END IF;
    IF OLD.voided_at IS NOT NULL
        OR NEW.voided_at IS NULL
        OR NEW.invoice_id <> OLD.invoice_id
        OR NEW.amount <> OLD.amount
        OR NEW.method <> OLD.method
        OR NEW.reference IS DISTINCT FROM OLD.reference THEN
        RAISE EXCEPTION 'A payment can only be voided, once';
    END IF;
    RETURN NEW;
END
$$ LANGUAGE plpgsql;

CREATE TRIGGER t_payment_void_only
    BEFORE UPDATE OR DELETE ON t_payment
    FOR EACH ROW EXECUTE FUNCTION allow_payment_void_only();

CREATE TABLE t_invoice_counter (
    facility_id uuid PRIMARY KEY REFERENCES m_facility (id),
    last_number bigint NOT NULL
);

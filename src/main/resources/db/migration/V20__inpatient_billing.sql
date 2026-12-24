ALTER TABLE m_room ADD COLUMN daily_rate bigint NOT NULL DEFAULT 0 CHECK (daily_rate >= 0);
ALTER TABLE t_bed_assignment ADD COLUMN daily_rate bigint NOT NULL DEFAULT 0 CHECK (daily_rate >= 0);

ALTER TABLE t_invoice DROP CONSTRAINT t_invoice_check;
ALTER TABLE t_invoice ADD CONSTRAINT ck_invoice_paid_amount CHECK (paid_amount >= 0);

ALTER TABLE t_payment ALTER COLUMN invoice_id DROP NOT NULL;
ALTER TABLE t_payment ADD COLUMN encounter_id uuid REFERENCES t_encounter (id);
ALTER TABLE t_payment ADD CONSTRAINT ck_payment_target CHECK (invoice_id IS NOT NULL OR encounter_id IS NOT NULL);
ALTER TABLE t_payment DROP CONSTRAINT t_payment_amount_check;
ALTER TABLE t_payment ADD CONSTRAINT ck_payment_amount CHECK (amount <> 0);
CREATE INDEX idx_payment_encounter ON t_payment (encounter_id);

CREATE OR REPLACE FUNCTION allow_payment_void_only() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Payments are never deleted';
    END IF;
    IF OLD.voided_at IS NOT NULL
        OR NEW.amount <> OLD.amount
        OR NEW.method <> OLD.method
        OR NEW.reference IS DISTINCT FROM OLD.reference
        OR NEW.encounter_id IS DISTINCT FROM OLD.encounter_id THEN
        RAISE EXCEPTION 'A payment can only be voided, once';
    END IF;
    IF OLD.invoice_id IS NULL AND NEW.invoice_id IS NOT NULL AND NEW.voided_at IS NULL THEN
        RETURN NEW;
    END IF;
    IF NEW.voided_at IS NULL OR NEW.invoice_id IS DISTINCT FROM OLD.invoice_id THEN
        RAISE EXCEPTION 'A payment can only be voided, once';
    END IF;
    RETURN NEW;
END
$$ LANGUAGE plpgsql;

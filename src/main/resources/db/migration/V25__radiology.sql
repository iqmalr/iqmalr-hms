ALTER TABLE t_service_order
    ADD COLUMN accession_number varchar(16) UNIQUE,
    ADD COLUMN impression       text;

CREATE SEQUENCE seq_accession_number;

CREATE OR REPLACE FUNCTION reject_closed_service_order_change() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Service orders are never deleted';
    END IF;
    IF OLD.status IN ('VALIDATED', 'CANCELLED') THEN
        RAISE EXCEPTION 'A closed service order cannot be changed';
    END IF;
    RETURN NEW;
END
$$ LANGUAGE plpgsql;

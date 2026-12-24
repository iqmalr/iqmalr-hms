ALTER TABLE t_service_order
    ADD COLUMN category     varchar(20),
    ADD COLUMN specimen     varchar(100),
    ADD COLUMN validated_by uuid,
    ADD COLUMN validated_at timestamptz;

ALTER TABLE t_service_order DISABLE TRIGGER t_service_order_immutable;
UPDATE t_service_order o SET category = s.category FROM m_service s WHERE s.id = o.service_id;
ALTER TABLE t_service_order ENABLE TRIGGER t_service_order_immutable;

ALTER TABLE t_service_order ALTER COLUMN category SET NOT NULL;

CREATE OR REPLACE FUNCTION reject_closed_service_order_change() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Service orders are never deleted';
    END IF;
    IF OLD.status IN ('VALIDATED', 'CANCELLED')
        OR (OLD.status = 'RESULTED' AND OLD.category <> 'LABORATORY') THEN
        RAISE EXCEPTION 'A closed service order cannot be changed';
    END IF;
    RETURN NEW;
END
$$ LANGUAGE plpgsql;

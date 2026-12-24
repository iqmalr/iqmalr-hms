CREATE TABLE t_service_order (
    id            uuid PRIMARY KEY,
    facility_id   uuid        NOT NULL REFERENCES m_facility (id),
    encounter_id  uuid        NOT NULL REFERENCES t_encounter (id),
    service_id    uuid        NOT NULL REFERENCES m_service (id),
    status        varchar(10) NOT NULL,
    ordered_by    uuid        NOT NULL,
    performed_by  uuid,
    performed_at  timestamptz,
    result        text,
    resulted_by   uuid,
    resulted_at   timestamptz,
    cancel_reason varchar(500),
    created_at    timestamptz,
    updated_at    timestamptz
);
CREATE INDEX idx_service_order_encounter ON t_service_order (encounter_id);

CREATE FUNCTION reject_closed_service_order_change() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Service orders are never deleted';
    END IF;
    IF OLD.status IN ('RESULTED', 'CANCELLED') THEN
        RAISE EXCEPTION 'A closed service order cannot be changed';
    END IF;
    RETURN NEW;
END
$$ LANGUAGE plpgsql;

CREATE TRIGGER t_service_order_immutable
    BEFORE UPDATE OR DELETE ON t_service_order
    FOR EACH ROW EXECUTE FUNCTION reject_closed_service_order_change();

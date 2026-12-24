CREATE TABLE t_medication_order (
    id                      uuid PRIMARY KEY,
    facility_id             uuid    NOT NULL REFERENCES m_facility (id),
    encounter_id            uuid    NOT NULL REFERENCES t_encounter (id),
    medicine_id             uuid    NOT NULL REFERENCES m_medicine (id),
    quantity                integer NOT NULL CHECK (quantity > 0),
    instructions            varchar(500),
    allergy_override_reason varchar(500),
    prescriber_id           uuid    NOT NULL,
    stopped_at              timestamptz,
    stopped_by              uuid,
    stop_reason             varchar(500),
    created_at              timestamptz,
    updated_at              timestamptz
);
CREATE INDEX idx_medication_order_encounter ON t_medication_order (encounter_id);

CREATE TABLE t_medication_administration (
    id          uuid PRIMARY KEY,
    facility_id uuid    NOT NULL REFERENCES m_facility (id),
    order_id    uuid    NOT NULL REFERENCES t_medication_order (id),
    quantity    integer NOT NULL CHECK (quantity > 0),
    given_by    uuid    NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz
);
CREATE INDEX idx_medication_administration_order ON t_medication_administration (order_id);

CREATE TRIGGER t_medication_administration_append_only
    BEFORE UPDATE OR DELETE ON t_medication_administration
    FOR EACH ROW EXECUTE FUNCTION reject_change();

CREATE TABLE t_diet_order (
    id           uuid PRIMARY KEY,
    facility_id  uuid        NOT NULL REFERENCES m_facility (id),
    encounter_id uuid        NOT NULL REFERENCES t_encounter (id),
    form         varchar(10) NOT NULL,
    instructions varchar(500),
    ordered_by   uuid        NOT NULL,
    stopped_at   timestamptz,
    created_at   timestamptz,
    updated_at   timestamptz
);
CREATE UNIQUE INDEX uq_diet_order_active ON t_diet_order (encounter_id) WHERE stopped_at IS NULL;
CREATE INDEX idx_diet_order_encounter ON t_diet_order (encounter_id, created_at);

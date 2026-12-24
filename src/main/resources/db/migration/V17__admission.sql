ALTER TABLE t_encounter ALTER COLUMN schedule_id DROP NOT NULL;
ALTER TABLE t_encounter ALTER COLUMN queue_number DROP NOT NULL;
ALTER TABLE t_encounter ADD CONSTRAINT ck_encounter_outpatient_queue
    CHECK (type <> 'AMB' OR (schedule_id IS NOT NULL AND queue_number IS NOT NULL));
ALTER TABLE t_encounter ADD COLUMN source_encounter_id uuid REFERENCES t_encounter (id);

DROP INDEX uq_encounter_patient_department_date;
CREATE UNIQUE INDEX uq_encounter_patient_department_date
    ON t_encounter (patient_id, department_id, visit_date) WHERE status <> 'CANCELLED' AND type = 'AMB';

CREATE TABLE t_bed_assignment (
    id           uuid PRIMARY KEY,
    facility_id  uuid        NOT NULL REFERENCES m_facility (id),
    encounter_id uuid        NOT NULL REFERENCES t_encounter (id),
    patient_id   uuid        NOT NULL REFERENCES m_patient (id),
    bed_id       uuid        NOT NULL REFERENCES m_bed (id),
    assigned_at  timestamptz NOT NULL,
    released_at  timestamptz,
    created_at   timestamptz,
    updated_at   timestamptz
);
CREATE UNIQUE INDEX uq_bed_assignment_bed ON t_bed_assignment (bed_id) WHERE released_at IS NULL;
CREATE UNIQUE INDEX uq_bed_assignment_patient ON t_bed_assignment (facility_id, patient_id) WHERE released_at IS NULL;
CREATE INDEX idx_bed_assignment_encounter ON t_bed_assignment (encounter_id);

CREATE TABLE t_encounter (
    id              uuid PRIMARY KEY,
    facility_id     uuid        NOT NULL REFERENCES m_facility (id),
    patient_id      uuid        NOT NULL REFERENCES m_patient (id),
    schedule_id     uuid        NOT NULL REFERENCES m_practice_schedule (id),
    department_id   uuid        NOT NULL REFERENCES m_department (id),
    practitioner_id uuid        NOT NULL REFERENCES m_practitioner (id),
    visit_date      date        NOT NULL,
    queue_number    integer     NOT NULL,
    status          varchar(20) NOT NULL,
    version         bigint      NOT NULL DEFAULT 0,
    created_at      timestamptz,
    updated_at      timestamptz,
    UNIQUE (facility_id, department_id, visit_date, queue_number)
);
CREATE UNIQUE INDEX uq_encounter_patient_department_date
    ON t_encounter (patient_id, department_id, visit_date) WHERE status <> 'CANCELLED';
CREATE INDEX idx_encounter_schedule_date ON t_encounter (schedule_id, visit_date);

CREATE TABLE t_encounter_status_history (
    id           uuid PRIMARY KEY,
    facility_id  uuid        NOT NULL REFERENCES m_facility (id),
    encounter_id uuid        NOT NULL REFERENCES t_encounter (id),
    from_status  varchar(20),
    to_status    varchar(20) NOT NULL,
    user_id      uuid,
    reason       varchar(500),
    created_at   timestamptz,
    updated_at   timestamptz
);
CREATE INDEX idx_encounter_history_encounter ON t_encounter_status_history (encounter_id, created_at);

CREATE TRIGGER t_encounter_status_history_append_only
    BEFORE UPDATE OR DELETE ON t_encounter_status_history
    FOR EACH ROW EXECUTE FUNCTION reject_change();

CREATE TABLE t_queue_counter (
    facility_id   uuid    NOT NULL REFERENCES m_facility (id),
    department_id uuid    NOT NULL REFERENCES m_department (id),
    visit_date    date    NOT NULL,
    last_number   integer NOT NULL,
    PRIMARY KEY (facility_id, department_id, visit_date)
);

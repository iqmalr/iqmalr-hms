CREATE TABLE t_triage (
    id              uuid PRIMARY KEY,
    facility_id     uuid         NOT NULL REFERENCES m_facility (id),
    encounter_id    uuid         NOT NULL REFERENCES t_encounter (id),
    level           varchar(6)   NOT NULL,
    arrival_mode    varchar(10)  NOT NULL,
    referred        boolean      NOT NULL,
    chief_complaint varchar(500) NOT NULL,
    airway          varchar(500),
    breathing       varchar(500),
    circulation     varchar(500),
    disability      varchar(500),
    exposure        varchar(500),
    recorded_by     uuid         NOT NULL,
    created_at      timestamptz,
    updated_at      timestamptz
);
CREATE INDEX idx_triage_encounter ON t_triage (encounter_id, created_at);

CREATE TRIGGER t_triage_append_only
    BEFORE UPDATE OR DELETE ON t_triage
    FOR EACH ROW EXECUTE FUNCTION reject_change();

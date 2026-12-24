CREATE TABLE t_progress_note (
    id           uuid PRIMARY KEY,
    facility_id  uuid        NOT NULL REFERENCES m_facility (id),
    encounter_id uuid        NOT NULL REFERENCES t_encounter (id),
    author_id    uuid        NOT NULL,
    author_role  varchar(12) NOT NULL,
    subjective   text,
    objective    text,
    assessment   text,
    plan         text,
    created_at   timestamptz,
    updated_at   timestamptz
);
CREATE INDEX idx_progress_note_encounter ON t_progress_note (encounter_id, created_at);

CREATE TRIGGER t_progress_note_append_only
    BEFORE UPDATE OR DELETE ON t_progress_note
    FOR EACH ROW EXECUTE FUNCTION reject_change();

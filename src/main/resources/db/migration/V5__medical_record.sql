CREATE TABLE t_vital_sign (
    id               uuid PRIMARY KEY,
    facility_id      uuid NOT NULL REFERENCES m_facility (id),
    encounter_id     uuid NOT NULL REFERENCES t_encounter (id),
    systolic         integer,
    diastolic        integer,
    heart_rate       integer,
    respiratory_rate integer,
    temperature      numeric(4, 1),
    weight           numeric(5, 2),
    height           numeric(5, 2),
    recorded_by      uuid,
    created_at       timestamptz,
    updated_at       timestamptz
);
CREATE INDEX idx_vital_sign_encounter ON t_vital_sign (encounter_id);

CREATE TABLE t_clinical_note (
    id           uuid PRIMARY KEY,
    facility_id  uuid        NOT NULL REFERENCES m_facility (id),
    encounter_id uuid        NOT NULL UNIQUE REFERENCES t_encounter (id),
    patient_id   uuid        NOT NULL REFERENCES m_patient (id),
    author_id    uuid        NOT NULL,
    subjective   text,
    objective    text,
    assessment   text,
    plan         text,
    status       varchar(10) NOT NULL,
    signed_at    timestamptz,
    signed_by    uuid,
    created_at   timestamptz,
    updated_at   timestamptz
);
CREATE INDEX idx_clinical_note_patient ON t_clinical_note (patient_id, signed_at DESC);

CREATE TABLE t_diagnosis (
    id          uuid PRIMARY KEY,
    facility_id uuid        NOT NULL REFERENCES m_facility (id),
    note_id     uuid        NOT NULL REFERENCES t_clinical_note (id),
    icd10_code  varchar(10) NOT NULL REFERENCES m_icd10 (code),
    is_primary  boolean     NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz,
    UNIQUE (note_id, icd10_code)
);
CREATE UNIQUE INDEX uq_diagnosis_primary ON t_diagnosis (note_id) WHERE is_primary;

CREATE TABLE t_procedure (
    id          uuid PRIMARY KEY,
    facility_id uuid    NOT NULL REFERENCES m_facility (id),
    note_id     uuid    NOT NULL REFERENCES t_clinical_note (id),
    service_id  uuid    NOT NULL REFERENCES m_service (id),
    quantity    integer NOT NULL CHECK (quantity > 0),
    created_at  timestamptz,
    updated_at  timestamptz
);
CREATE INDEX idx_procedure_note ON t_procedure (note_id);

CREATE TABLE t_clinical_note_addendum (
    id          uuid PRIMARY KEY,
    facility_id uuid NOT NULL REFERENCES m_facility (id),
    note_id     uuid NOT NULL REFERENCES t_clinical_note (id),
    text        text NOT NULL,
    author_id   uuid NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz
);
CREATE INDEX idx_addendum_note ON t_clinical_note_addendum (note_id);

CREATE FUNCTION reject_signed_note_change() RETURNS trigger AS $$
BEGIN
    IF OLD.status = 'SIGNED' THEN
        RAISE EXCEPTION 'A signed clinical note cannot be changed';
    END IF;
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Clinical notes are never deleted';
    END IF;
    RETURN NEW;
END
$$ LANGUAGE plpgsql;

CREATE TRIGGER t_clinical_note_immutable
    BEFORE UPDATE OR DELETE ON t_clinical_note
    FOR EACH ROW EXECUTE FUNCTION reject_signed_note_change();

-- Diagnoses and procedures are frozen with their note. A diagnosis update that keeps its clinical
-- columns is still allowed, so an integration reference can be stored after signing.
CREATE FUNCTION reject_signed_note_child_change() RETURNS trigger AS $$
DECLARE
    target_note uuid;
BEGIN
    IF TG_OP = 'INSERT' THEN
        target_note := NEW.note_id;
    ELSE
        target_note := OLD.note_id;
    END IF;
    IF EXISTS (SELECT 1 FROM t_clinical_note WHERE id = target_note AND status = 'SIGNED') THEN
        IF TG_OP = 'UPDATE' AND TG_TABLE_NAME = 't_diagnosis'
            AND NEW.note_id = OLD.note_id
            AND NEW.icd10_code = OLD.icd10_code
            AND NEW.is_primary = OLD.is_primary THEN
            RETURN NEW;
        END IF;
        RAISE EXCEPTION '% of a signed clinical note cannot be changed', TG_TABLE_NAME;
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END
$$ LANGUAGE plpgsql;

CREATE TRIGGER t_diagnosis_immutable
    BEFORE INSERT OR UPDATE OR DELETE ON t_diagnosis
    FOR EACH ROW EXECUTE FUNCTION reject_signed_note_child_change();

CREATE TRIGGER t_procedure_immutable
    BEFORE INSERT OR UPDATE OR DELETE ON t_procedure
    FOR EACH ROW EXECUTE FUNCTION reject_signed_note_child_change();

CREATE TRIGGER t_clinical_note_addendum_append_only
    BEFORE UPDATE OR DELETE ON t_clinical_note_addendum
    FOR EACH ROW EXECUTE FUNCTION reject_change();

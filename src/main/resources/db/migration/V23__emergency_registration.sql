ALTER TABLE m_patient ADD COLUMN unidentified boolean NOT NULL DEFAULT false;
ALTER TABLE m_patient ADD COLUMN merged_into_id uuid REFERENCES m_patient (id);

CREATE UNIQUE INDEX uq_encounter_open_emergency
    ON t_encounter (facility_id, patient_id) WHERE type = 'EMER' AND status IN ('REGISTERED', 'IN_CONSULTATION');

CREATE OR REPLACE FUNCTION reject_signed_note_change() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE'
        AND to_jsonb(NEW) - 'patient_id' = to_jsonb(OLD) - 'patient_id'
        AND EXISTS (SELECT 1 FROM m_patient WHERE id = OLD.patient_id AND merged_into_id = NEW.patient_id) THEN
        RETURN NEW;
    END IF;
    IF OLD.status = 'SIGNED' THEN
        RAISE EXCEPTION 'A signed clinical note cannot be changed';
    END IF;
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Clinical notes are never deleted';
    END IF;
    RETURN NEW;
END
$$ LANGUAGE plpgsql;

ALTER TABLE m_service ADD COLUMN icd9_code varchar(10);
ALTER TABLE t_procedure ADD COLUMN satusehat_id varchar(100);

CREATE OR REPLACE FUNCTION reject_signed_note_child_change() RETURNS trigger AS $$
DECLARE
    target_note uuid;
BEGIN
    IF TG_OP = 'INSERT' THEN
        target_note := NEW.note_id;
    ELSE
        target_note := OLD.note_id;
    END IF;
    IF EXISTS (SELECT 1 FROM t_clinical_note WHERE id = target_note AND status = 'SIGNED') THEN
        IF TG_OP = 'UPDATE' THEN
            IF TG_TABLE_NAME = 't_diagnosis' THEN
                IF NEW.note_id = OLD.note_id AND NEW.icd10_code = OLD.icd10_code AND NEW.is_primary = OLD.is_primary THEN
                    RETURN NEW;
                END IF;
            ELSIF TG_TABLE_NAME = 't_procedure' THEN
                IF to_jsonb(NEW) - 'satusehat_id' = to_jsonb(OLD) - 'satusehat_id' THEN
                    RETURN NEW;
                END IF;
            END IF;
        END IF;
        RAISE EXCEPTION '% of a signed clinical note cannot be changed', TG_TABLE_NAME;
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END
$$ LANGUAGE plpgsql;

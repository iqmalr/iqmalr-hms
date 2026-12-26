CREATE TABLE t_referral (
    id              uuid PRIMARY KEY,
    facility_id     uuid         NOT NULL REFERENCES m_facility (id),
    encounter_id    uuid         NOT NULL REFERENCES t_encounter (id),
    direction       varchar(3)   NOT NULL,
    facility_name   varchar(150) NOT NULL,
    referral_number varchar(50),
    diagnosis_code  varchar(10)  NOT NULL REFERENCES m_icd10 (code),
    reason          varchar(500) NOT NULL,
    recorded_by     uuid         NOT NULL,
    created_at      timestamptz,
    updated_at      timestamptz
);
CREATE INDEX idx_referral_encounter ON t_referral (encounter_id, created_at);

CREATE TRIGGER t_referral_append_only
    BEFORE UPDATE OR DELETE ON t_referral
    FOR EACH ROW EXECUTE FUNCTION reject_change();

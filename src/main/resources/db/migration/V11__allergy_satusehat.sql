ALTER TABLE m_patient_allergy
    ADD COLUMN snomed_code  varchar(20),
    ADD COLUMN category     varchar(20),
    ADD COLUMN satusehat_id varchar(100);

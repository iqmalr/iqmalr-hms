CREATE TABLE t_vital_sign_observation (
    vital_sign_id uuid         NOT NULL REFERENCES t_vital_sign (id),
    loinc_code    varchar(10)  NOT NULL,
    satusehat_id  varchar(100) NOT NULL,
    PRIMARY KEY (vital_sign_id, loinc_code)
);

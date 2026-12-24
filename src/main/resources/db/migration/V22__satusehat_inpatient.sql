ALTER TABLE m_bed ADD COLUMN satusehat_location_id varchar(100);
ALTER TABLE m_service ADD COLUMN loinc_code varchar(20);
ALTER TABLE t_service_order ADD COLUMN specimen_code varchar(20);

CREATE TABLE t_satusehat_resource (
    source_id     uuid         NOT NULL,
    resource_type varchar(30)  NOT NULL,
    satusehat_id  varchar(100) NOT NULL,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    PRIMARY KEY (source_id, resource_type)
);

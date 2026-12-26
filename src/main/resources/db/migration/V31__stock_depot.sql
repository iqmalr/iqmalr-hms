CREATE TABLE m_depot (
    id          uuid PRIMARY KEY,
    facility_id uuid         NOT NULL REFERENCES m_facility (id),
    name        varchar(100) NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz,
    CONSTRAINT uq_depot_name UNIQUE (facility_id, name)
);

ALTER TABLE t_stock_batch ADD COLUMN depot_id uuid REFERENCES m_depot (id);
ALTER TABLE t_stock_batch DROP CONSTRAINT t_stock_batch_facility_id_medicine_id_batch_number_key;
ALTER TABLE t_stock_batch ADD CONSTRAINT uq_stock_batch_depot
    UNIQUE NULLS NOT DISTINCT (facility_id, depot_id, medicine_id, batch_number);

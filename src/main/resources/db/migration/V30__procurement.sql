CREATE TABLE m_supplier (
    id          uuid PRIMARY KEY,
    facility_id uuid         NOT NULL REFERENCES m_facility (id),
    name        varchar(150) NOT NULL,
    phone       varchar(30),
    created_at  timestamptz,
    updated_at  timestamptz,
    CONSTRAINT uq_supplier_name UNIQUE (facility_id, name)
);

CREATE TABLE t_purchase_order (
    id          uuid PRIMARY KEY,
    facility_id uuid        NOT NULL REFERENCES m_facility (id),
    supplier_id uuid        NOT NULL REFERENCES m_supplier (id),
    status      varchar(10) NOT NULL,
    ordered_by  uuid        NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz
);
CREATE INDEX idx_purchase_order_created ON t_purchase_order (facility_id, created_at);

CREATE TABLE t_purchase_order_item (
    id                uuid PRIMARY KEY,
    facility_id       uuid    NOT NULL REFERENCES m_facility (id),
    order_id          uuid    NOT NULL REFERENCES t_purchase_order (id),
    medicine_id       uuid    NOT NULL REFERENCES m_medicine (id),
    quantity          integer NOT NULL CHECK (quantity > 0),
    unit_price        bigint  NOT NULL CHECK (unit_price >= 0),
    received_quantity integer NOT NULL CHECK (received_quantity BETWEEN 0 AND quantity),
    created_at        timestamptz,
    updated_at        timestamptz,
    CONSTRAINT uq_purchase_order_item UNIQUE (order_id, medicine_id)
);

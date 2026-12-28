CREATE TABLE t_staff_shift (
    id          uuid PRIMARY KEY,
    facility_id uuid        NOT NULL REFERENCES m_facility (id),
    user_id     uuid        NOT NULL REFERENCES m_user_account (id),
    shift_date  date        NOT NULL,
    shift       varchar(10) NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz,
    CONSTRAINT uq_staff_shift UNIQUE (facility_id, user_id, shift_date, shift)
);
CREATE INDEX idx_staff_shift_date ON t_staff_shift (facility_id, shift_date);

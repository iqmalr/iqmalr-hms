CREATE TABLE m_ward (
    id          uuid PRIMARY KEY,
    facility_id uuid         NOT NULL REFERENCES m_facility (id),
    name        varchar(100) NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz,
    deleted_at  timestamptz
);
CREATE UNIQUE INDEX uq_ward_name ON m_ward (facility_id, lower(name)) WHERE deleted_at IS NULL;

CREATE TABLE m_room (
    id          uuid PRIMARY KEY,
    facility_id uuid         NOT NULL REFERENCES m_facility (id),
    ward_id     uuid         NOT NULL REFERENCES m_ward (id),
    name        varchar(100) NOT NULL,
    care_class  varchar(20)  NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz,
    deleted_at  timestamptz
);
CREATE UNIQUE INDEX uq_room_name ON m_room (ward_id, lower(name)) WHERE deleted_at IS NULL;

CREATE TABLE m_bed (
    id          uuid PRIMARY KEY,
    facility_id uuid        NOT NULL REFERENCES m_facility (id),
    room_id     uuid        NOT NULL REFERENCES m_room (id),
    code        varchar(20) NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz,
    deleted_at  timestamptz
);
CREATE UNIQUE INDEX uq_bed_code ON m_bed (room_id, lower(code)) WHERE deleted_at IS NULL;

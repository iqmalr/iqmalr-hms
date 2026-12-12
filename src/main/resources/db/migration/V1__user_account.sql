CREATE TABLE m_user_account (
    id          uuid PRIMARY KEY,
    username    varchar(50)  NOT NULL UNIQUE,
    password    varchar(255) NOT NULL,
    created_at  timestamp(6),
    updated_at  timestamp(6),
    deleted_at  timestamp(6)
);

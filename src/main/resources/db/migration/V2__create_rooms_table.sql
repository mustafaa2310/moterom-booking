CREATE TABLE rooms (
    id         UUID PRIMARY KEY,
    name       VARCHAR(255) NOT NULL UNIQUE,
    capacity   INT          NOT NULL,
    location   VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL
);

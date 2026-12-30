CREATE TABLE users (
    id         UUID PRIMARY KEY, -- same id as in Keycloak
    name       VARCHAR(120) NOT NULL,
    email      VARCHAR(254) NOT NULL CONSTRAINT users_email_key UNIQUE,
    document   VARCHAR(11)  NOT NULL CONSTRAINT users_document_key UNIQUE,
    birth_date DATE         NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

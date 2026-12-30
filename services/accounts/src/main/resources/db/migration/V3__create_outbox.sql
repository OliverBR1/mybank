-- Events waiting to be published. Each row is deleted once SNS accepts it.
CREATE TABLE outbox (
    id             UUID PRIMARY KEY, -- event id
    position       BIGINT GENERATED ALWAYS AS IDENTITY UNIQUE,
    type           VARCHAR(100) NOT NULL,
    payload        TEXT         NOT NULL,
    correlation_id VARCHAR(64),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

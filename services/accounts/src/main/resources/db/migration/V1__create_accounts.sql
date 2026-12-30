CREATE TABLE accounts (
    id           UUID PRIMARY KEY,
    user_id      UUID          NOT NULL CONSTRAINT accounts_user_id_key UNIQUE, -- same id as in Keycloak
    holder_name  VARCHAR(120)  NOT NULL, -- copy received in UserRegistered
    holder_email VARCHAR(254)  NOT NULL, -- copy received in UserRegistered
    number       VARCHAR(9)    NOT NULL CONSTRAINT accounts_number_key UNIQUE,
    balance      NUMERIC(19,2) NOT NULL CONSTRAINT accounts_balance_check CHECK (balance >= 0),
    created_at   TIMESTAMPTZ   NOT NULL
);

CREATE TABLE entries (
    id         UUID PRIMARY KEY,
    account_id UUID          NOT NULL REFERENCES accounts,
    type       VARCHAR(6)    NOT NULL CONSTRAINT entries_type_check CHECK (type IN ('CREDIT', 'DEBIT')),
    amount     NUMERIC(19,2) NOT NULL CONSTRAINT entries_amount_check CHECK (amount > 0),
    reason     VARCHAR(30)   NOT NULL,
    created_at TIMESTAMPTZ   NOT NULL
);

CREATE FUNCTION reject_entry_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'entries are immutable';
END;
$$;

CREATE TRIGGER entries_are_immutable BEFORE UPDATE OR DELETE ON entries
    FOR EACH ROW EXECUTE FUNCTION reject_entry_change();

CREATE TABLE transfers (
    id                     UUID PRIMARY KEY,
    source_account_id      UUID          NOT NULL REFERENCES accounts,
    destination_account_id UUID          NOT NULL REFERENCES accounts,
    amount                 NUMERIC(19,2) NOT NULL CONSTRAINT transfers_amount_check CHECK (amount > 0),
    idempotency_key        UUID          NOT NULL, -- chosen by the caller, so that a repeated request moves money once
    created_at             TIMESTAMPTZ   NOT NULL,
    CONSTRAINT transfers_idempotency_key UNIQUE (source_account_id, idempotency_key),
    CONSTRAINT transfers_accounts_check CHECK (source_account_id <> destination_account_id)
);

ALTER TABLE entries
    ADD COLUMN transfer_id UUID REFERENCES transfers,
    ADD CONSTRAINT entries_transfer_check CHECK ((reason = 'TRANSFER') = (transfer_id IS NOT NULL)),
    -- One debit and one credit for each transfer
    ADD CONSTRAINT entries_transfer_type_key UNIQUE (transfer_id, type);

CREATE INDEX entries_statement_idx ON entries (account_id, created_at DESC, id DESC);

-- The rule that protects the entries now protects the transfers too.
ALTER FUNCTION reject_entry_change() RENAME TO reject_change;

CREATE OR REPLACE FUNCTION reject_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% are immutable', TG_TABLE_NAME;
END;
$$;

CREATE TRIGGER transfers_are_immutable BEFORE UPDATE OR DELETE ON transfers
    FOR EACH ROW EXECUTE FUNCTION reject_change();

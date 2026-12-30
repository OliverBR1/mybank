package com.techoliver.accounts.adapters.out.persistence;

import com.techoliver.accounts.adapters.out.outbox.Outbox;
import com.techoliver.accounts.application.port.out.TransferRepository;
import com.techoliver.accounts.domain.Account;
import com.techoliver.accounts.domain.ExecutedTransfer;
import com.techoliver.accounts.domain.Transfer;
import com.techoliver.accounts.domain.TransferCompleted;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Repository
class PostgresTransferRepository implements TransferRepository {

    private final JdbcClient jdbc;
    private final Outbox outbox;

    PostgresTransferRepository(JdbcClient jdbc, Outbox outbox) {
        this.jdbc = jdbc;
        this.outbox = outbox;
    }

    @Override
    public Optional<Transfer> findByIdempotencyKey(UUID sourceAccountId, UUID idempotencyKey) {
        return jdbc.sql("""
                        SELECT id, source_account_id, destination_account_id, amount, idempotency_key, created_at
                        FROM transfers WHERE source_account_id = ? AND idempotency_key = ?
                        """)
                .params(sourceAccountId, idempotencyKey)
                .query((row, index) -> new Transfer(row.getObject("id", UUID.class),
                        row.getObject("source_account_id", UUID.class),
                        row.getObject("destination_account_id", UUID.class), row.getBigDecimal("amount"),
                        row.getObject("idempotency_key", UUID.class),
                        row.getObject("created_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(ExecutedTransfer executed, TransferCompleted event) {
        var transfer = executed.transfer();
        jdbc.sql("""
                        INSERT INTO transfers (id, source_account_id, destination_account_id, amount, idempotency_key,
                                               created_at)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """)
                .params(transfer.id(), transfer.sourceAccountId(), transfer.destinationAccountId(),
                        transfer.amount(), transfer.idempotencyKey(), transfer.createdAt().atOffset(ZoneOffset.UTC))
                .update();
        updateBalance(executed.source());
        updateBalance(executed.destination());
        EntryTable.insert(jdbc, executed.debit());
        EntryTable.insert(jdbc, executed.credit());
        outbox.add(event);
    }

    private void updateBalance(Account account) {
        jdbc.sql("UPDATE accounts SET balance = ? WHERE id = ?").params(account.balance(), account.id()).update();
    }
}

package com.techoliver.accounts.adapters.out.persistence;

import com.techoliver.accounts.application.port.out.AccountRepository;
import com.techoliver.accounts.domain.Account;
import com.techoliver.accounts.domain.AccountNumber;
import com.techoliver.accounts.domain.Entry;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Repository
class PostgresAccountRepository implements AccountRepository {

    private final JdbcClient jdbc;

    PostgresAccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public boolean create(Account account, Entry firstEntry) {
        var createdAt = firstEntry.createdAt().atOffset(ZoneOffset.UTC);
        var inserted = jdbc.sql("""
                        INSERT INTO accounts (id, user_id, holder_name, holder_email, number, balance, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (user_id) DO NOTHING
                        """)
                .params(account.id(), account.userId(), account.holderName(), account.holderEmail(),
                        account.number().value(), account.balance(), createdAt)
                .update();
        if (inserted == 0) {
            return false;
        }
        jdbc.sql("INSERT INTO entries (id, account_id, type, amount, reason, created_at) VALUES (?, ?, ?, ?, ?, ?)")
                .params(firstEntry.id(), account.id(), firstEntry.type().name(), firstEntry.amount(),
                        firstEntry.reason().name(), createdAt)
                .update();
        return true;
    }

    @Override
    public Optional<Account> findByUserId(UUID userId) {
        return jdbc.sql("""
                        SELECT id, user_id, holder_name, holder_email, number, balance
                        FROM accounts WHERE user_id = ?
                        """)
                .param(userId)
                .query((row, index) -> new Account(row.getObject("id", UUID.class),
                        row.getObject("user_id", UUID.class), row.getString("holder_name"),
                        row.getString("holder_email"), new AccountNumber(row.getString("number")),
                        row.getBigDecimal("balance")))
                .optional();
    }
}

package com.techoliver.accounts.adapters.out.persistence;

import com.techoliver.accounts.application.port.out.AccountRepository;
import com.techoliver.accounts.domain.Account;
import com.techoliver.accounts.domain.AccountNumber;
import com.techoliver.accounts.domain.Entry;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
class PostgresAccountRepository implements AccountRepository {

    private static final String SELECT =
            "SELECT id, user_id, holder_name, holder_email, number, balance FROM accounts ";

    private final JdbcClient jdbc;

    PostgresAccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public boolean create(Account account, Entry firstEntry) {
        var inserted = jdbc.sql("""
                        INSERT INTO accounts (id, user_id, holder_name, holder_email, number, balance, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (user_id) DO NOTHING
                        """)
                .params(account.id(), account.userId(), account.holderName(), account.holderEmail(),
                        account.number().value(), account.balance(), firstEntry.createdAt().atOffset(ZoneOffset.UTC))
                .update();
        if (inserted == 0) {
            return false;
        }
        EntryTable.insert(jdbc, firstEntry);
        return true;
    }

    @Override
    public Optional<Account> findByUserId(UUID userId) {
        return jdbc.sql(SELECT + "WHERE user_id = ?").param(userId)
                .query(PostgresAccountRepository::toAccount).optional();
    }

    @Override
    public Optional<Account> findByNumber(AccountNumber number) {
        return jdbc.sql(SELECT + "WHERE number = ?").param(number.value())
                .query(PostgresAccountRepository::toAccount).optional();
    }

    /** Always locks in the same order. Otherwise two opposite transfers could wait for each other forever. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<UUID, Account> lock(Set<UUID> ids) {
        return jdbc.sql(SELECT + "WHERE id IN (:ids) ORDER BY id FOR UPDATE").param("ids", ids)
                .query(PostgresAccountRepository::toAccount).list().stream()
                .collect(Collectors.toMap(Account::id, Function.identity()));
    }

    private static Account toAccount(ResultSet row, int index) throws SQLException {
        return new Account(row.getObject("id", UUID.class), row.getObject("user_id", UUID.class),
                row.getString("holder_name"), row.getString("holder_email"),
                new AccountNumber(row.getString("number")), row.getBigDecimal("balance"));
    }
}

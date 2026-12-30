package com.techoliver.accounts.adapters.out.persistence;

import com.techoliver.accounts.domain.Entry;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.ZoneOffset;

final class EntryTable {

    private EntryTable() {
    }

    static void insert(JdbcClient jdbc, Entry entry) {
        jdbc.sql("""
                        INSERT INTO entries (id, account_id, type, amount, reason, transfer_id, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """)
                .params(entry.id(), entry.accountId(), entry.type().name(), entry.amount(), entry.reason().name(),
                        entry.transferId(), entry.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }
}

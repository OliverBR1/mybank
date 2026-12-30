package com.techoliver.accounts.adapters.out.persistence;

import com.techoliver.accounts.application.port.out.StatementRepository;
import com.techoliver.accounts.domain.Entry;
import com.techoliver.accounts.domain.MaskedName;
import com.techoliver.accounts.domain.Statement;
import com.techoliver.accounts.domain.StatementPeriod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Repository
class PostgresStatementRepository implements StatementRepository {

    private static final String IN_PERIOD = "WHERE e.account_id = ? AND e.created_at >= ? AND e.created_at < ? ";

    private final JdbcClient jdbc;

    PostgresStatementRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Statement find(UUID accountId, StatementPeriod period, int page, int size) {
        var start = period.start().atOffset(ZoneOffset.UTC);
        var end = period.end().atOffset(ZoneOffset.UTC);
        var total = jdbc.sql("SELECT count(*) FROM entries e " + IN_PERIOD)
                .params(accountId, start, end).query(Long.class).single();
        var items = jdbc.sql("""
                        SELECT e.id, e.account_id, e.type, e.amount, e.reason, e.transfer_id, e.created_at,
                               other.holder_name AS counterpart
                        FROM entries e
                        LEFT JOIN transfers t ON t.id = e.transfer_id
                        LEFT JOIN accounts other ON other.id = CASE e.type
                            WHEN 'DEBIT' THEN t.destination_account_id ELSE t.source_account_id END
                        """ + IN_PERIOD + "ORDER BY e.created_at DESC, e.id DESC LIMIT ? OFFSET ?")
                .params(accountId, start, end, size, (long) page * size)
                .query(PostgresStatementRepository::toItem).list();
        return new Statement(items, total);
    }

    private static Statement.Item toItem(ResultSet row, int index) throws SQLException {
        var entry = new Entry(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                Entry.Type.valueOf(row.getString("type")), row.getBigDecimal("amount"),
                Entry.Reason.valueOf(row.getString("reason")), row.getObject("transfer_id", UUID.class),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
        var counterpart = row.getString("counterpart");
        return new Statement.Item(entry, counterpart == null ? null : MaskedName.of(counterpart));
    }
}

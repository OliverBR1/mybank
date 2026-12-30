package com.techoliver.accounts.adapters.in.web.dto;

import com.techoliver.accounts.domain.Statement;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record StatementResponseDto(List<Item> items, int page, int size, long totalItems, long totalPages) {

    public static StatementResponseDto from(Statement statement, int page, int size) {
        return new StatementResponseDto(statement.items().stream().map(Item::from).toList(), page, size,
                statement.totalItems(), Math.ceilDiv(statement.totalItems(), size));
    }

    /** @param counterpartName the other person in a transfer, or null when there is none */
    public record Item(UUID id, String type, String reason, BigDecimal amount, String counterpartName,
                       Instant createdAt) {

        private static Item from(Statement.Item item) {
            var entry = item.entry();
            return new Item(entry.id(), entry.type().name(), entry.reason().name(), entry.amount(),
                    item.counterpart() == null ? null : item.counterpart().value(), entry.createdAt());
        }
    }
}

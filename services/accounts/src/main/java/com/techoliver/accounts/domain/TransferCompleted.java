package com.techoliver.accounts.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Tells the other services about a transfer, with what they need to notify both people. */
public record TransferCompleted(UUID eventId, Instant occurredAt, UUID transferId, BigDecimal amount,
                                Party sender, Party recipient) {

    public static TransferCompleted of(ExecutedTransfer executed) {
        var transfer = executed.transfer();
        return new TransferCompleted(UUID.randomUUID(), transfer.createdAt(), transfer.id(), transfer.amount(),
                Party.of(executed.source()), Party.of(executed.destination()));
    }

    public record Party(String name, String email) {

        private static Party of(Account account) {
            return new Party(account.holderName(), account.holderEmail());
        }
    }
}

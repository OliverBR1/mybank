package com.techoliver.accounts.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A movement in an account. Entries never change, and the balance is always their sum.
 *
 * @param transferId the transfer that caused it, or null when there is none
 */
public record Entry(UUID id, UUID accountId, Type type, BigDecimal amount, Reason reason, UUID transferId,
                    Instant createdAt) {

    public enum Type { CREDIT, DEBIT }

    public enum Reason { INITIAL_BALANCE, TRANSFER }

    public Entry {
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("The amount must be positive");
        }
    }

    public static Entry initialBalance(Account account, Instant createdAt) {
        return new Entry(UUID.randomUUID(), account.id(), Type.CREDIT, account.balance(), Reason.INITIAL_BALANCE,
                null, createdAt);
    }

    static Entry debit(Transfer transfer) {
        return of(transfer, transfer.sourceAccountId(), Type.DEBIT);
    }

    static Entry credit(Transfer transfer) {
        return of(transfer, transfer.destinationAccountId(), Type.CREDIT);
    }

    private static Entry of(Transfer transfer, UUID accountId, Type type) {
        return new Entry(UUID.randomUUID(), accountId, type, transfer.amount(), Reason.TRANSFER, transfer.id(),
                transfer.createdAt());
    }
}

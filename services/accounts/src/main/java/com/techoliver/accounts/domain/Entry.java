package com.techoliver.accounts.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A movement in an account. Entries never change, and the balance is always their sum. */
public record Entry(UUID id, UUID accountId, Type type, BigDecimal amount, Reason reason, Instant createdAt) {

    public enum Type { CREDIT, DEBIT }

    public enum Reason { INITIAL_BALANCE }

    public Entry {
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("The amount must be positive");
        }
    }

    public static Entry initialBalance(Account account, Instant createdAt) {
        return new Entry(UUID.randomUUID(), account.id(), Type.CREDIT, account.balance(), Reason.INITIAL_BALANCE,
                createdAt);
    }
}

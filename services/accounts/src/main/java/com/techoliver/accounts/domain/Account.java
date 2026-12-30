package com.techoliver.accounts.domain;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** The holder's name and e-mail are a copy of what the users service announced. */
public record Account(UUID id, UUID userId, String holderName, String holderEmail, AccountNumber number,
                      BigDecimal balance) {

    public static final BigDecimal INITIAL_BALANCE = new BigDecimal("1000.00");

    public Account {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(holderName, "holderName");
        Objects.requireNonNull(holderEmail, "holderEmail");
        Objects.requireNonNull(number, "number");
        Objects.requireNonNull(balance, "balance");
        if (balance.signum() < 0) {
            throw new IllegalArgumentException("The balance cannot be negative");
        }
    }

    public static Account open(UUID userId, String holderName, String holderEmail, AccountNumber number) {
        return new Account(UUID.randomUUID(), userId, holderName, holderEmail, number, INITIAL_BALANCE);
    }

    Account withdraw(TransferAmount amount) {
        if (balance.compareTo(amount.value()) < 0) {
            throw new InsufficientBalanceException();
        }
        return withBalance(balance.subtract(amount.value()));
    }

    Account deposit(TransferAmount amount) {
        return withBalance(balance.add(amount.value()));
    }

    private Account withBalance(BigDecimal newBalance) {
        return new Account(id, userId, holderName, holderEmail, number, newBalance);
    }
}

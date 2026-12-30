package com.techoliver.accounts.domain;

import java.time.Instant;
import java.util.UUID;

/** A transfer with everything it changes: both accounts, already updated, and one entry in each. */
public record ExecutedTransfer(Transfer transfer, Account source, Account destination, Entry debit, Entry credit) {

    public static ExecutedTransfer of(Account source, Account destination, TransferAmount amount,
                                      UUID idempotencyKey, Instant createdAt) {
        if (source.id().equals(destination.id())) {
            throw new SameAccountException();
        }
        var transfer = new Transfer(UUID.randomUUID(), source.id(), destination.id(), amount.value(),
                idempotencyKey, createdAt);
        return new ExecutedTransfer(transfer, source.withdraw(amount), destination.deposit(amount),
                Entry.debit(transfer), Entry.credit(transfer));
    }
}

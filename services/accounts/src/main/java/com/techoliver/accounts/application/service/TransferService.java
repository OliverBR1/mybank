package com.techoliver.accounts.application.service;

import com.techoliver.accounts.application.port.in.TransferUseCase;
import com.techoliver.accounts.application.port.out.AccountRepository;
import com.techoliver.accounts.application.port.out.TransferRepository;
import com.techoliver.accounts.application.port.out.UnitOfWork;
import com.techoliver.accounts.domain.AccountNotFoundException;
import com.techoliver.accounts.domain.AccountNumber;
import com.techoliver.accounts.domain.ExecutedTransfer;
import com.techoliver.accounts.domain.FieldChecks;
import com.techoliver.accounts.domain.IdempotencyKeyReusedException;
import com.techoliver.accounts.domain.RecipientNotFoundException;
import com.techoliver.accounts.domain.TransferAmount;
import com.techoliver.accounts.domain.TransferCompleted;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

public class TransferService implements TransferUseCase {

    private final AccountRepository accounts;
    private final TransferRepository transfers;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public TransferService(AccountRepository accounts, TransferRepository transfers, UnitOfWork unitOfWork,
                           Clock clock) {
        this.accounts = accounts;
        this.transfers = transfers;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    @Override
    public Receipt transfer(Command command) {
        var checks = new FieldChecks();
        var number = checks.check("destinationNumber", () -> new AccountNumber(command.destinationNumber()));
        var amount = checks.check("amount", () -> new TransferAmount(command.amount()));
        checks.throwIfInvalid();
        return unitOfWork.run(() -> transfer(command.userId(), command.idempotencyKey(), number, amount));
    }

    private Receipt transfer(UUID userId, UUID idempotencyKey, AccountNumber number, TransferAmount amount) {
        var sourceId = accounts.findByUserId(userId).orElseThrow(() -> new AccountNotFoundException(userId)).id();
        var destinationId = accounts.findByNumber(number).orElseThrow(RecipientNotFoundException::new).id();
        // The balances read above may already be outdated. Only the locked ones count.
        var locked = accounts.lock(new HashSet<>(List.of(sourceId, destinationId)));

        // Looked up only after the lock, so that a simultaneous repetition finds the first transfer.
        var previous = transfers.findByIdempotencyKey(sourceId, idempotencyKey);
        if (previous.isPresent()) {
            if (!previous.get().matches(destinationId, amount)) {
                throw new IdempotencyKeyReusedException();
            }
            return new Receipt(previous.get(), locked.get(destinationId));
        }

        // The database keeps microseconds. Rounding here makes a repeated receipt identical to the first one.
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var executed = ExecutedTransfer.of(locked.get(sourceId), locked.get(destinationId), amount, idempotencyKey,
                now);
        transfers.save(executed, TransferCompleted.of(executed));
        return new Receipt(executed.transfer(), executed.destination());
    }
}

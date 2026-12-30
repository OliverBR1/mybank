package com.techoliver.accounts.application.port.in;

import com.techoliver.accounts.domain.Account;
import com.techoliver.accounts.domain.Transfer;

import java.math.BigDecimal;
import java.util.UUID;

public interface TransferUseCase {

    /**
     * Moves the money at once. A request repeated with the same key moves nothing and gets the first receipt.
     */
    Receipt transfer(Command command);

    record Command(UUID userId, UUID idempotencyKey, String destinationNumber, BigDecimal amount) {
    }

    record Receipt(Transfer transfer, Account destination) {
    }
}

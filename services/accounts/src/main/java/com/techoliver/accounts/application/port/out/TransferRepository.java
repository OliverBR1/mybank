package com.techoliver.accounts.application.port.out;

import com.techoliver.accounts.domain.ExecutedTransfer;
import com.techoliver.accounts.domain.Transfer;
import com.techoliver.accounts.domain.TransferCompleted;

import java.util.Optional;
import java.util.UUID;

public interface TransferRepository {

    Optional<Transfer> findByIdempotencyKey(UUID sourceAccountId, UUID idempotencyKey);

    /**
     * Saves the transfer, both balances, both entries and the event. Requires a unit of work that has locked the
     * accounts.
     */
    void save(ExecutedTransfer executed, TransferCompleted event);
}

package com.techoliver.accounts.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** @param idempotencyKey identifies the request, so that repeating it does not move the money again */
public record Transfer(UUID id, UUID sourceAccountId, UUID destinationAccountId, BigDecimal amount,
                       UUID idempotencyKey, Instant createdAt) {

    /** Whether a repeated request asks for this same transfer. */
    public boolean matches(UUID destinationAccountId, TransferAmount amount) {
        return this.destinationAccountId.equals(destinationAccountId)
                && this.amount.compareTo(amount.value()) == 0;
    }
}

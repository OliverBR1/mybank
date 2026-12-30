package com.techoliver.notifications.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** What the accounts service announces after a transfer. */
public record TransferCompleted(UUID eventId, Instant occurredAt, BigDecimal amount, Party sender, Party recipient) {

    public TransferCompleted {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(sender, "sender");
        Objects.requireNonNull(recipient, "recipient");
    }

    public record Party(String name, String email) {

        public Party {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(email, "email");
        }
    }
}

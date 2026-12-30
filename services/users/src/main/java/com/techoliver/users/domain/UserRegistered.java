package com.techoliver.users.domain;

import java.time.Instant;
import java.util.UUID;

/** Tells the other services about a new user. The document stays out because none of them needs it. */
public record UserRegistered(UUID eventId, Instant occurredAt, UUID userId, FullName name, Email email) {

    public static UserRegistered of(User user, Instant occurredAt) {
        return new UserRegistered(UUID.randomUUID(), occurredAt, user.id(), user.name(), user.email());
    }
}

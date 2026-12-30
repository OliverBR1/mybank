package com.techoliver.users.adapters.out.outbox;

import com.techoliver.users.domain.UserRegistered;
import org.slf4j.MDC;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Stores events in the same transaction as the data, so that neither is saved without the other. */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Outbox {

    static final String USER_REGISTERED = "UserRegistered";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    Outbox(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void add(UserRegistered event) {
        var payload = new UserRegisteredPayload(event.eventId(), event.occurredAt(), event.userId(),
                event.name().value(), event.email().value());
        jdbc.sql("INSERT INTO outbox (id, type, payload, correlation_id) VALUES (?, ?, ?, ?)")
                .params(event.eventId(), USER_REGISTERED, json.writeValueAsString(payload), MDC.get("correlationId"))
                .update();
    }

    /** Locks the event, so that two instances of the service never publish the same one at the same time. */
    Optional<PendingEvent> next() {
        return jdbc.sql("""
                        SELECT id, type, payload, correlation_id FROM outbox
                        ORDER BY position LIMIT 1 FOR UPDATE SKIP LOCKED
                        """)
                .query(PendingEvent.class).optional();
    }

    void remove(PendingEvent event) {
        jdbc.sql("DELETE FROM outbox WHERE id = ?").param(event.id()).update();
    }

    /** The format other services read. Keep it in sync with contracts/user-registered.json. */
    record UserRegisteredPayload(UUID eventId, Instant occurredAt, UUID userId, String name, String email) {
    }

    record PendingEvent(UUID id, String type, String payload, String correlationId) {
    }
}

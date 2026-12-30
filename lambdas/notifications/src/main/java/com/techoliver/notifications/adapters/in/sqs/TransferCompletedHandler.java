package com.techoliver.notifications.adapters.in.sqs;

import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse;
import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse.BatchItemFailure;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.techoliver.notifications.application.port.in.NotifyTransferUseCase;
import com.techoliver.notifications.domain.TransferCompleted;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;

/**
 * Notifies the people of each transfer in the batch. Only the messages reported as failed come back later and,
 * after five failures, SQS moves them to the DLQ.
 */
public class TransferCompletedHandler {

    private final NotifyTransferUseCase notifyTransfer;
    private final JsonMapper json = new JsonMapper();
    private final JsonLog log = new JsonLog(json);

    public TransferCompletedHandler(NotifyTransferUseCase notifyTransfer) {
        this.notifyTransfer = notifyTransfer;
    }

    public SQSBatchResponse handle(SQSEvent batch) {
        var failures = new ArrayList<BatchItemFailure>();
        for (var message : batch.getRecords()) {
            var correlationId = correlationId(message);
            try {
                var event = json.readValue(message.getBody(), TransferCompletedPayload.class).toDomain();
                var count = notifyTransfer.notify(event);
                log.info(count == 0 ? "Ignored the repeated event " + event.eventId()
                        : "Sent " + count + " e-mails for the event " + event.eventId(), correlationId);
            } catch (RuntimeException e) {
                log.error("Could not process the message " + message.getMessageId(), correlationId, e);
                failures.add(new BatchItemFailure(message.getMessageId()));
            }
        }
        return new SQSBatchResponse(failures);
    }

    private static String correlationId(SQSEvent.SQSMessage message) {
        var attributes = message.getMessageAttributes();
        var attribute = attributes == null ? null : attributes.get("correlationId");
        return attribute == null ? null : attribute.getStringValue();
    }

    /** The format sent by the accounts service. Keep it in sync with contracts/transfer-completed.json. */
    record TransferCompletedPayload(UUID eventId, Instant occurredAt, BigDecimal amount, PartyPayload sender,
                                    PartyPayload recipient) {

        private TransferCompleted toDomain() {
            return new TransferCompleted(eventId, occurredAt, amount, PartyPayload.toDomain(sender),
                    PartyPayload.toDomain(recipient));
        }
    }

    record PartyPayload(String name, String email) {

        private static TransferCompleted.Party toDomain(PartyPayload party) {
            return party == null ? null : new TransferCompleted.Party(party.name(), party.email());
        }
    }
}

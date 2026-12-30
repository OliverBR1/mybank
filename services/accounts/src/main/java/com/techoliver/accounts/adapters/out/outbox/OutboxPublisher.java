package com.techoliver.accounts.adapters.out.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.MessageAttributeValue;

import java.util.HashMap;

/**
 * Sends the stored events to SNS, in order. An event may be sent twice if the service stops before
 * removing it, so whoever receives it must ignore repetitions.
 */
@Component
class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final Outbox outbox;
    private final SnsClient sns;
    private final TransactionOperations transaction;
    private final OutboxProperties properties;

    OutboxPublisher(Outbox outbox, SnsClient sns, TransactionOperations transaction, OutboxProperties properties) {
        this.outbox = outbox;
        this.sns = sns;
        this.transaction = transaction;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${mybank.outbox.publish-interval}")
    void publishPending() {
        try {
            while (Boolean.TRUE.equals(transaction.execute(status -> publishNext()))) {
                // Continues until the outbox is empty.
            }
        } catch (RuntimeException e) {
            log.warn("Could not publish the pending events, trying again soon: {}", e.toString());
        }
    }

    private boolean publishNext() {
        var next = outbox.next();
        next.ifPresent(event -> {
            var attributes = new HashMap<String, MessageAttributeValue>();
            attributes.put("eventType", attribute(event.type()));
            if (event.correlationId() != null) {
                attributes.put("correlationId", attribute(event.correlationId()));
            }
            sns.publish(request -> request.topicArn(properties.topicArn(event.type()))
                    .message(event.payload())
                    .messageAttributes(attributes));
            outbox.remove(event);
            log.atInfo().addKeyValue("correlationId", event.correlationId())
                    .log("Published {} {}", event.type(), event.id());
        });
        return next.isPresent();
    }

    private static MessageAttributeValue attribute(String value) {
        return MessageAttributeValue.builder().dataType("String").stringValue(value).build();
    }
}

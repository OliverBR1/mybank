package com.techoliver.accounts.adapters.out.outbox;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties("mybank.outbox")
record OutboxProperties(@NotBlank String transferCompletedTopicArn, @NotNull Duration publishInterval) {

    String topicArn(String eventType) {
        if (Outbox.TRANSFER_COMPLETED.equals(eventType)) {
            return transferCompletedTopicArn;
        }
        throw new IllegalArgumentException("No topic for the event " + eventType);
    }
}

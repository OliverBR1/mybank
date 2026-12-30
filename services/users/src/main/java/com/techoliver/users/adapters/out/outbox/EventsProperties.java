package com.techoliver.users.adapters.out.outbox;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties("mybank.events")
record EventsProperties(@NotBlank String userRegisteredTopicArn, @NotNull Duration publishInterval) {

    String topicArn(String eventType) {
        if (Outbox.USER_REGISTERED.equals(eventType)) {
            return userRegisteredTopicArn;
        }
        throw new IllegalArgumentException("No topic for the event " + eventType);
    }
}

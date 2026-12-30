package com.techoliver.accounts.adapters.in.messaging;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** @param retryDelay pause before reading again after the queue could not be read */
@Validated
@ConfigurationProperties("mybank.events")
record EventsProperties(@NotBlank String userRegisteredQueue, @NotNull Duration retryDelay) {
}

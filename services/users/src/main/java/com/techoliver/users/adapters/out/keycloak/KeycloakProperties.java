package com.techoliver.users.adapters.out.keycloak;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** @param adminUrl admin API of the realm, such as http://localhost:8081/admin/realms/mybank */
@Validated
@ConfigurationProperties("mybank.keycloak")
record KeycloakProperties(@NotBlank String adminUrl,
                          @NotNull Duration connectTimeout,
                          @NotNull Duration readTimeout) {
}

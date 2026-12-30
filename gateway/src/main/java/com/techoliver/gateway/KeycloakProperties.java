package com.techoliver.gateway;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** @param realmUrl public address of the realm, such as http://localhost:8081/realms/mybank */
@Validated
@ConfigurationProperties("mybank.keycloak")
record KeycloakProperties(@NotBlank String realmUrl,
                          @NotBlank String clientId,
                          @NotBlank String clientSecret,
                          @NotNull Duration connectTimeout,
                          @NotNull Duration readTimeout) {

    String endpoint(String name) {
        return realmUrl + "/protocol/openid-connect/" + name;
    }
}

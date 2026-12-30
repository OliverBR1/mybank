package com.techoliver.users.adapters.out.keycloak;

import com.techoliver.users.application.port.out.IdentityProvider;
import com.techoliver.users.application.port.out.IdentityProviderException;
import com.techoliver.users.domain.Registration;
import com.techoliver.users.domain.UserAlreadyExistsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.UUID;

@Component
class KeycloakIdentityProvider implements IdentityProvider {

    private static final Logger log = LoggerFactory.getLogger(KeycloakIdentityProvider.class);

    private final RestClient keycloak;

    KeycloakIdentityProvider(RestClient keycloakAdminClient) {
        this.keycloak = keycloakAdminClient;
    }

    @Override
    public UUID createLogin(Registration registration) {
        try {
            var location = keycloak.post().uri("/users")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(NewUser.from(registration))
                    .retrieve()
                    .toBodilessEntity()
                    .getHeaders()
                    .getLocation();
            var path = location.getPath();
            return UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
        } catch (HttpClientErrorException.Conflict e) {
            throw new UserAlreadyExistsException();
        } catch (RestClientException | OAuth2AuthorizationException e) {
            throw new IdentityProviderException("Could not create the login", e);
        }
    }

    @Override
    public void deleteLogin(UUID id) {
        try {
            keycloak.delete().uri("/users/{id}", id).retrieve().toBodilessEntity();
        } catch (RestClientException | OAuth2AuthorizationException e) {
            log.error("Login {} has no profile and could not be removed. Delete it in Keycloak.", id, e);
            throw new IdentityProviderException("Could not delete the login", e);
        }
    }

    private record NewUser(String username, String email, String firstName, String lastName,
                           boolean enabled, boolean emailVerified, List<Credential> credentials) {

        static NewUser from(Registration registration) {
            var email = registration.email().value();
            return new NewUser(email, email, registration.name().first(), registration.name().last(),
                    true, false, List.of(new Credential("password", registration.password().value(), false)));
        }
    }

    private record Credential(String type, String value, boolean temporary) {
    }
}

package com.techoliver.gateway;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Also ends the Keycloak session. Otherwise the next login would not ask for the password.
 * It calls Keycloak directly because the usual browser redirect would put a token in the URL.
 */
class KeycloakLogoutHandler implements LogoutHandler {

    private static final Logger log = LoggerFactory.getLogger(KeycloakLogoutHandler.class);

    private final RestClient logoutEndpoint;
    private final KeycloakProperties properties;
    private final OAuth2AuthorizedClientRepository authorizedClients;

    KeycloakLogoutHandler(RestClient logoutEndpoint, KeycloakProperties properties,
                          OAuth2AuthorizedClientRepository authorizedClients) {
        this.logoutEndpoint = logoutEndpoint;
        this.properties = properties;
        this.authorizedClients = authorizedClients;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        OAuth2AuthorizedClient client = authorizedClients.loadAuthorizedClient(
                KeycloakConfig.REGISTRATION_ID, authentication, request);
        if (client == null || client.getRefreshToken() == null) {
            return;
        }
        var form = new LinkedMultiValueMap<String, String>();
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("refresh_token", client.getRefreshToken().getTokenValue());
        try {
            logoutEndpoint.post().contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                    .retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            // The local session still ends. Keycloak's own session expires after its idle time.
            log.warn("Could not end the Keycloak session", e);
        }
    }
}

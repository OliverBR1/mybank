package com.techoliver.users.adapters.out.keycloak;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

@Configuration
@EnableConfigurationProperties(KeycloakProperties.class)
class KeycloakConfig {

    private static final String REGISTRATION_ID = "keycloak-admin";

    /** Calls the admin API as this service, whoever the current user is. */
    @Bean
    RestClient keycloakAdminClient(KeycloakProperties properties,
                                   ClientRegistrationRepository registrations,
                                   OAuth2AuthorizedClientService authorizedClients) {
        var requestFactory = requestFactory(properties);

        var tokenClient = new RestClientClientCredentialsTokenResponseClient();
        tokenClient.setRestClient(RestClient.builder()
                .requestFactory(requestFactory)
                .messageConverters(converters -> {
                    converters.clear();
                    converters.add(new FormHttpMessageConverter());
                    converters.add(new OAuth2AccessTokenResponseHttpMessageConverter());
                })
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build());

        var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, authorizedClients);
        manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
                .clientCredentials(credentials -> credentials.accessTokenResponseClient(tokenClient))
                .build());

        var service = new AnonymousAuthenticationToken("users-service", "users-service",
                AuthorityUtils.createAuthorityList("ROLE_SERVICE"));
        var authentication = new OAuth2ClientHttpRequestInterceptor(manager);
        authentication.setClientRegistrationIdResolver(request -> REGISTRATION_ID);
        authentication.setPrincipalResolver(request -> service);
        authentication.setAuthorizationFailureHandler(
                OAuth2ClientHttpRequestInterceptor.authorizationFailureHandler(authorizedClients));

        return RestClient.builder()
                .baseUrl(properties.adminUrl())
                .requestFactory(requestFactory)
                .requestInterceptor(authentication)
                .build();
    }

    private static ClientHttpRequestFactory requestFactory(KeycloakProperties properties) {
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
        factory.setReadTimeout(properties.readTimeout());
        return factory;
    }
}

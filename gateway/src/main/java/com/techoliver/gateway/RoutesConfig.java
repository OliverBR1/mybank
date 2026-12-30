package com.techoliver.gateway;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.JdkClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.autoconfigure.ClientHttpRequestFactoryBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

import java.net.http.HttpClient;

import static org.springframework.cloud.gateway.server.mvc.filter.AfterFilterFunctions.removeResponseHeader;
import static org.springframework.cloud.gateway.server.mvc.filter.AfterFilterFunctions.rewriteResponseHeader;
import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.stripPrefix;
import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.filter.TokenRelayFilterFunctions.tokenRelay;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.GET;
import static org.springframework.web.servlet.function.RequestPredicates.path;

/** Each service is published under /api. Every other page belongs to the site. */
@Configuration
class RoutesConfig {

    @Bean
    RouterFunction<ServerResponse> usersRoute(@Value("${mybank.services.users}") String url) {
        return serviceRoute("users", "/api/users/**", url);
    }

    @Bean
    RouterFunction<ServerResponse> accountsRoute(@Value("${mybank.services.accounts}") String url) {
        return serviceRoute("accounts", "/api/accounts/**", url);
    }

    /** Same address as the API, so the session cookie works without opening the API to other sites. */
    @Bean
    RouterFunction<ServerResponse> siteRoute(@Value("${mybank.site-url}") String url) {
        return route("site")
                .route(GET("/**").and(path("/api/**").or(path("/actuator/**")).negate()), http())
                .before(uri(url))
                .before(RoutesConfig::replaceCallerHeaders)
                .build();
    }

    /** Without this, each call offers to switch to HTTP/2, and the Angular development server hangs up. */
    @Bean
    ClientHttpRequestFactoryBuilderCustomizer<JdkClientHttpRequestFactoryBuilder> http1() {
        return builder -> builder.withHttpClientCustomizer(client -> client.version(HttpClient.Version.HTTP_1_1));
    }

    private static RouterFunction<ServerResponse> serviceRoute(String id, String path, String url) {
        return route(id)
                .route(path(path), http())
                .before(uri(url))
                .before(stripPrefix(1))
                .before(RoutesConfig::replaceCallerHeaders)
                .filter(tokenRelay())
                .after(removeResponseHeader(CorrelationIdFilter.HEADER))
                .after(rewriteResponseHeader(HttpHeaders.LOCATION, "^/", "/api/"))
                .build();
    }

    /** The session cookie stays in the gateway, and only the gateway says who the user is. */
    private static ServerRequest replaceCallerHeaders(ServerRequest request) {
        return ServerRequest.from(request).headers(headers -> {
            headers.remove(HttpHeaders.COOKIE);
            headers.remove(HttpHeaders.AUTHORIZATION);
            headers.set(CorrelationIdFilter.HEADER, MDC.get(CorrelationIdFilter.MDC_KEY));
        }).build();
    }
}

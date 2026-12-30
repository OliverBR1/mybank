package com.techoliver.gateway;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            KeycloakLogoutHandler keycloakLogout,
                                            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors,
                                            @Value("${mybank.home-url}") String homeUrl,
                                            @Value("${mybank.login-error-url}") String loginErrorUrl)
            throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/users").permitAll()
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/api/**", "/actuator/**").authenticated()
                        // The site. Its pages are public, and the data they show comes from the API.
                        .requestMatchers(HttpMethod.GET, "/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2Login(login -> login
                        .defaultSuccessUrl(homeUrl, true)
                        .failureUrl(loginErrorUrl))
                .logout(logout -> logout
                        .addLogoutHandler(keycloakLogout)
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                // The site reads the XSRF-TOKEN cookie and sends it back in the X-XSRF-TOKEN header.
                .csrf(CsrfConfigurer::spa)
                // The site decides when to open the login page, so an API call never becomes a redirect.
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, e) ->
                                errors.resolveException(request, response, null, e))
                        .accessDeniedHandler((request, response, e) ->
                                errors.resolveException(request, response, null, e)))
                .requestCache(cache -> cache.disable())
                .build();
    }
}

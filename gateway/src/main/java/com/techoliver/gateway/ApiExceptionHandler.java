package com.techoliver.gateway;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.ClientAuthorizationException;
import org.springframework.security.oauth2.client.ClientAuthorizationRequiredException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler
    ProblemDetail handle(AuthenticationException e) {
        return loginRequired();
    }

    /** Usually a missing or outdated CSRF token. */
    @ExceptionHandler
    ProblemDetail handle(AccessDeniedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
                "Não foi possível confirmar a origem do pedido. Atualize a página e tente novamente.");
    }

    /** The access token could not be renewed. */
    @ExceptionHandler
    ProblemDetail handle(ClientAuthorizationException e, HttpServletRequest request) {
        var endedInKeycloak = e instanceof ClientAuthorizationRequiredException
                || OAuth2ErrorCodes.INVALID_GRANT.equals(e.getError().getErrorCode());
        if (!endedInKeycloak) {
            log.error("Could not renew the access token", e);
            return unavailable();
        }
        var session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return loginRequired();
    }

    @ExceptionHandler
    ProblemDetail handle(ResourceAccessException e) {
        log.error("Service unreachable", e);
        return unavailable();
    }

    /** Already logged by the filter. */
    @ExceptionHandler
    ProblemDetail handle(SessionFailureFilter.SessionStoreUnavailableException e) {
        return unavailable();
    }

    private static ProblemDetail loginRequired() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Entre na sua conta para continuar.");
    }

    private static ProblemDetail unavailable() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Serviço indisponível no momento. Tente novamente em instantes.");
    }
}

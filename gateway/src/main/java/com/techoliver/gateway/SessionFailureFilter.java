package com.techoliver.gateway;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.session.web.http.SessionRepositoryFilter;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;

/**
 * Answers when the session cannot be read or saved. It surrounds the session filter, because most of these errors
 * happen outside the reach of {@link ApiExceptionHandler}.
 */
@Component
@Order(SessionRepositoryFilter.DEFAULT_ORDER - 1)
class SessionFailureFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(SessionFailureFilter.class);

    private final HandlerExceptionResolver errors;
    private final String loginErrorUrl;

    SessionFailureFilter(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors,
                         @Value("${mybank.login-error-url}") String loginErrorUrl) {
        this.errors = errors;
        this.loginErrorUrl = loginErrorUrl;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | RuntimeException e) {
            var cause = e instanceof ServletException && e.getCause() != null ? e.getCause() : e;
            if (cause instanceof DataAccessException failure) {
                log.error("Session store unavailable", failure);
                answer(request, response, new SessionStoreUnavailableException(failure));
            } else if (endedMeanwhile(cause)) {
                answer(request, response, new InsufficientAuthenticationException("Session ended", cause));
            } else {
                throw e;
            }
        }
    }

    private void answer(HttpServletRequest request, HttpServletResponse response, RuntimeException error)
            throws IOException {
        // The session is saved before the answer leaves, so a committed answer is complete.
        if (response.isCommitted()) {
            return;
        }
        // Drops what a service may have answered, such as its Content-Length.
        response.reset();
        response.setHeader(CorrelationIdFilter.HEADER, MDC.get(CorrelationIdFilter.MDC_KEY));
        response.setHeader("Cache-Control", "no-store");
        if (isLoginPage(request)) {
            response.sendRedirect(loginErrorUrl);
        } else {
            errors.resolveException(request, response, null, error);
        }
    }

    /** The browser itself opens these addresses, so the user would see the raw error. */
    private static boolean isLoginPage(HttpServletRequest request) {
        var path = request.getRequestURI();
        return path.startsWith("/oauth2/") || path.startsWith("/login/");
    }

    /** RedisSessionRepository has no specific exception for a session deleted during the request. */
    private static boolean endedMeanwhile(Throwable e) {
        return e instanceof IllegalStateException && "Session was invalidated".equals(e.getMessage());
    }

    static final class SessionStoreUnavailableException extends RuntimeException {

        SessionStoreUnavailableException(DataAccessException cause) {
            super(cause);
        }
    }
}

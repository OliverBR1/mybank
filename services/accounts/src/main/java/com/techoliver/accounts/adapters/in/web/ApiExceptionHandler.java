package com.techoliver.accounts.adapters.in.web;

import com.techoliver.accounts.domain.AccountNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    /** Expected for a moment after the registration, until the event arrives. */
    @ExceptionHandler
    ProblemDetail handle(AccountNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
                "Sua conta ainda está sendo aberta. Tente novamente em instantes.");
    }
}

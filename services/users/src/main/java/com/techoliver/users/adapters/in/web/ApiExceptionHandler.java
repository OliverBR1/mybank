package com.techoliver.users.adapters.in.web;

import com.techoliver.users.application.port.out.IdentityProviderException;
import com.techoliver.users.domain.InvalidRegistrationException;
import com.techoliver.users.domain.UserAlreadyExistsException;
import com.techoliver.users.domain.UserNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler
    ProblemDetail handle(InvalidRegistrationException e) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Verifique os campos informados.");
        problem.setProperty("errors", e.errors());
        return problem;
    }

    /** Does not say which of the two is taken, so nobody can use it to look up a CPF. */
    @ExceptionHandler
    ProblemDetail handle(UserAlreadyExistsException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "E-mail ou CPF já cadastrado.");
    }

    @ExceptionHandler
    ProblemDetail handle(UserNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Usuário não encontrado.");
    }

    @ExceptionHandler
    ProblemDetail handle(IdentityProviderException e) {
        log.error("Identity provider failure", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Não foi possível concluir o cadastro agora. Tente novamente em instantes.");
    }
}

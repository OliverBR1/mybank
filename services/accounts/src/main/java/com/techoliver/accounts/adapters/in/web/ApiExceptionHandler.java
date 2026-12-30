package com.techoliver.accounts.adapters.in.web;

import com.techoliver.accounts.domain.AccountNotFoundException;
import com.techoliver.accounts.domain.IdempotencyKeyReusedException;
import com.techoliver.accounts.domain.InsufficientBalanceException;
import com.techoliver.accounts.domain.InvalidFieldsException;
import com.techoliver.accounts.domain.RecipientNotFoundException;
import com.techoliver.accounts.domain.SameAccountException;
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

    @ExceptionHandler
    ProblemDetail handle(InvalidFieldsException e) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Verifique os campos informados.");
        problem.setProperty("errors", e.errors());
        return problem;
    }

    @ExceptionHandler
    ProblemDetail handle(RecipientNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Não existe uma conta com esse número.");
    }

    @ExceptionHandler
    ProblemDetail handle(InsufficientBalanceException e) {
        return refused("Seu saldo não é suficiente para esta transferência.");
    }

    @ExceptionHandler
    ProblemDetail handle(SameAccountException e) {
        return refused("Escolha uma conta de destino diferente da sua.");
    }

    @ExceptionHandler
    ProblemDetail handle(IdempotencyKeyReusedException e) {
        return refused("Este pedido já foi usado em outra transferência. Comece uma nova.");
    }

    private static ProblemDetail refused(String detail) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, detail);
    }
}

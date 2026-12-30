package com.techoliver.users.adapters.in.web.dto;

import com.techoliver.users.application.port.in.RegisterUserUseCase;

import java.time.LocalDate;

public record UserRequestDto(String name,
                             String email,
                             String document,
                             LocalDate birthDate,
                             String password) {

    public RegisterUserUseCase.Command toCommand() {
        return new RegisterUserUseCase.Command(name, email, document, birthDate, password);
    }

    /** Leaves out the password and the document, so logging a request never exposes them. */
    @Override
    public String toString() {
        return "UserRequestDto[name=%s, email=%s]".formatted(name, email);
    }
}

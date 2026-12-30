package com.techoliver.users.application.port.in;

import com.techoliver.users.domain.User;

import java.time.LocalDate;

public interface RegisterUserUseCase {

    User register(Command command);

    record Command(String name, String email, String document, LocalDate birthDate, String password) {

        @Override
        public String toString() {
            return "RegisterUserUseCase.Command[***]";
        }
    }
}

package com.techoliver.users.domain;

import java.time.LocalDate;
import java.time.Period;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** Validated data of someone who is not a user yet. */
public record Registration(FullName name, Email email, Cpf document, LocalDate birthDate, Password password) {

    private static final int MINIMUM_AGE = 18;
    private static final int MAXIMUM_AGE = 130;

    /** Checks every field before failing, so the person sees all the problems at once. */
    public static Registration of(String name, String email, String document, LocalDate birthDate,
                                  String password, LocalDate today) {
        var errors = new LinkedHashMap<String, String>();
        var registration = new Registration(
                check(errors, "name", () -> new FullName(name)),
                check(errors, "email", () -> new Email(email)),
                check(errors, "document", () -> new Cpf(document)),
                check(errors, "birthDate", () -> requireAdult(birthDate, today)),
                check(errors, "password", () -> new Password(password)));
        if (!errors.isEmpty()) {
            throw new InvalidRegistrationException(errors);
        }
        return registration;
    }

    public User toUser(UUID id) {
        return new User(id, name, email, document, birthDate);
    }

    private static LocalDate requireAdult(LocalDate birthDate, LocalDate today) {
        int age = birthDate == null ? -1 : Period.between(birthDate, today).getYears();
        if (birthDate == null || birthDate.isAfter(today) || age > MAXIMUM_AGE) {
            throw new IllegalArgumentException("Informe uma data de nascimento válida.");
        }
        if (age < MINIMUM_AGE) {
            throw new IllegalArgumentException("É preciso ter pelo menos 18 anos.");
        }
        return birthDate;
    }

    private static <T> T check(Map<String, String> errors, String field, Supplier<T> value) {
        try {
            return value.get();
        } catch (IllegalArgumentException e) {
            errors.put(field, e.getMessage());
            return null;
        }
    }
}

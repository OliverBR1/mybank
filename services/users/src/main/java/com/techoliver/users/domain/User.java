package com.techoliver.users.domain;

import java.time.LocalDate;
import java.util.UUID;

/** The id is the one given by the identity provider, so it matches the subject of the access token. */
public record User(UUID id, FullName name, Email email, Cpf document, LocalDate birthDate) {
}

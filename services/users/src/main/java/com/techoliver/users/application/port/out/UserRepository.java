package com.techoliver.users.application.port.out;

import com.techoliver.users.domain.Cpf;
import com.techoliver.users.domain.Email;
import com.techoliver.users.domain.User;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

    boolean existsByEmailOrDocument(Email email, Cpf document);

    /** @throws com.techoliver.users.domain.UserAlreadyExistsException if the e-mail or document is taken */
    void save(User user);

    Optional<User> findById(UUID id);
}

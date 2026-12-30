package com.techoliver.users.application.port.out;

import com.techoliver.users.domain.Cpf;
import com.techoliver.users.domain.Email;
import com.techoliver.users.domain.User;
import com.techoliver.users.domain.UserRegistered;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

    boolean existsByEmailOrDocument(Email email, Cpf document);

    /**
     * Saves the user and the event together: either both are stored or neither is.
     *
     * @throws com.techoliver.users.domain.UserAlreadyExistsException if the e-mail or document is taken
     */
    void save(User user, UserRegistered event);

    Optional<User> findById(UUID id);
}

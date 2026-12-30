package com.techoliver.users.application.service;

import com.techoliver.users.application.port.in.RegisterUserUseCase;
import com.techoliver.users.application.port.out.IdentityProvider;
import com.techoliver.users.application.port.out.UserRepository;
import com.techoliver.users.domain.Registration;
import com.techoliver.users.domain.User;
import com.techoliver.users.domain.UserAlreadyExistsException;
import com.techoliver.users.domain.UserRegistered;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

public class RegisterUserService implements RegisterUserUseCase {

    private final UserRepository users;
    private final IdentityProvider identityProvider;
    private final Clock clock;

    public RegisterUserService(UserRepository users, IdentityProvider identityProvider, Clock clock) {
        this.users = users;
        this.identityProvider = identityProvider;
        this.clock = clock;
    }

    @Override
    public User register(Command command) {
        var registration = Registration.of(command.name(), command.email(), command.document(),
                command.birthDate(), command.password(), LocalDate.now(clock));
        if (users.existsByEmailOrDocument(registration.email(), registration.document())) {
            throw new UserAlreadyExistsException();
        }

        var user = registration.toUser(identityProvider.createLogin(registration));
        try {
            users.save(user, UserRegistered.of(user, clock.instant()));
        } catch (RuntimeException e) {
            undoLogin(user.id(), e);
            throw e;
        }
        return user;
    }

    /** Without this, the e-mail would stay taken by a login that has no profile. */
    private void undoLogin(UUID id, RuntimeException cause) {
        try {
            identityProvider.deleteLogin(id);
        } catch (RuntimeException e) {
            cause.addSuppressed(e);
        }
    }
}

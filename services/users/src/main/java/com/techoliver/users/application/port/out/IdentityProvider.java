package com.techoliver.users.application.port.out;

import com.techoliver.users.domain.Registration;

import java.util.UUID;

/** Owns the credentials and the login. */
public interface IdentityProvider {

    /**
     * @return the id of the new login
     * @throws com.techoliver.users.domain.UserAlreadyExistsException if the e-mail is taken
     * @throws IdentityProviderException if the provider fails or cannot be reached
     */
    UUID createLogin(Registration registration);

    void deleteLogin(UUID id);
}

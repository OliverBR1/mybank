package com.techoliver.accounts.application.port.in;

import java.util.UUID;

public interface OpenAccountUseCase {

    /**
     * Does nothing when the user already has an account, so the same request can be repeated safely.
     *
     * @return whether a new account was opened
     */
    boolean open(Command command);

    record Command(UUID userId, String name, String email) {
    }
}

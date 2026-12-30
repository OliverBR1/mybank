package com.techoliver.accounts.domain;

import java.util.UUID;

public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException(UUID userId) {
        super("No account for the user " + userId);
    }
}

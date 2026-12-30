package com.techoliver.accounts.domain;

public class RecipientNotFoundException extends RuntimeException {

    public RecipientNotFoundException() {
        super("No account has the given number");
    }
}

package com.techoliver.users.domain;

public class UserAlreadyExistsException extends RuntimeException {

    public UserAlreadyExistsException() {
        super("The e-mail or document is already registered");
    }
}

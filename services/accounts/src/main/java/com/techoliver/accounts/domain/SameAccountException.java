package com.techoliver.accounts.domain;

public class SameAccountException extends RuntimeException {

    public SameAccountException() {
        super("The source and the destination are the same account");
    }
}

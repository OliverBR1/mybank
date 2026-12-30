package com.techoliver.accounts.domain;

public class InsufficientBalanceException extends RuntimeException {

    public InsufficientBalanceException() {
        super("The balance does not cover the transfer");
    }
}

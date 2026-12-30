package com.techoliver.accounts.domain;

public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException() {
        super("The idempotency key belongs to a different transfer");
    }
}

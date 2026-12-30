package com.techoliver.users.domain;

/** Only passes through on its way to the identity provider. It is never stored or logged. */
public record Password(String value) {

    // Keep in sync with passwordPolicy in infra/keycloak/mybank-realm.json.
    private static final int MIN_LENGTH = 8;
    private static final int MAX_LENGTH = 128;

    public Password {
        if (value == null || value.isBlank() || value.length() < MIN_LENGTH || value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("A senha deve ter entre 8 e 128 caracteres.");
        }
    }

    @Override
    public String toString() {
        return "Password[***]";
    }
}

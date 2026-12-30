package com.techoliver.users.domain;

import java.util.Map;

public class InvalidRegistrationException extends RuntimeException {

    private final Map<String, String> errors;

    /** @param errors message to show for each invalid field */
    public InvalidRegistrationException(Map<String, String> errors) {
        super("Invalid registration fields: " + errors.keySet());
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> errors() {
        return errors;
    }
}

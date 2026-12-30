package com.techoliver.accounts.domain;

import java.util.Map;

public class InvalidFieldsException extends RuntimeException {

    private final Map<String, String> errors;

    /** @param errors message to show for each invalid field */
    public InvalidFieldsException(Map<String, String> errors) {
        super("Invalid fields: " + errors.keySet());
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> errors() {
        return errors;
    }
}

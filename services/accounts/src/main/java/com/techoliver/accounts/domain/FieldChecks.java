package com.techoliver.accounts.domain;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Checks every field before failing, so the person sees all the problems at once. */
public final class FieldChecks {

    private final Map<String, String> errors = new LinkedHashMap<>();

    /** @return null if the value is invalid, in which case {@link #throwIfInvalid} will fail */
    public <T> T check(String field, Supplier<T> value) {
        try {
            return value.get();
        } catch (IllegalArgumentException e) {
            errors.put(field, e.getMessage());
            return null;
        }
    }

    public void throwIfInvalid() {
        if (!errors.isEmpty()) {
            throw new InvalidFieldsException(errors);
        }
    }
}

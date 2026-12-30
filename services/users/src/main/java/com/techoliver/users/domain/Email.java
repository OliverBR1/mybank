package com.techoliver.users.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/** Always lower case, so the same address cannot be registered twice with different capitals. */
public record Email(String value) {

    private static final int MAX_LENGTH = 254;
    private static final Pattern FORMAT = Pattern.compile("[a-z0-9._%+-]+@([a-z0-9-]+\\.)+[a-z]{2,}");

    public Email {
        value = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        if (value.length() > MAX_LENGTH || !FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Informe um e-mail válido.");
        }
    }
}

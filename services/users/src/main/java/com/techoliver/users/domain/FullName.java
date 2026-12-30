package com.techoliver.users.domain;

import java.util.regex.Pattern;

/** At least a first and a last name. */
public record FullName(String value) {

    private static final int MAX_LENGTH = 120;
    private static final Pattern FORMAT = Pattern.compile("[\\p{L}\\p{M}'’.-]+( [\\p{L}\\p{M}'’.-]+)+");

    public FullName {
        value = value == null ? "" : value.strip().replaceAll("\\s+", " ");
        if (value.length() > MAX_LENGTH || !FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Informe nome e sobrenome, usando apenas letras.");
        }
    }

    public String first() {
        return value.substring(0, value.indexOf(' '));
    }

    public String last() {
        return value.substring(value.indexOf(' ') + 1);
    }
}

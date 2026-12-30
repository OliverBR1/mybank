package com.techoliver.users.domain;

import java.util.regex.Pattern;

/** Accepts "529.982.247-25" or "52998224725" and keeps only the digits. */
public record Cpf(String value) {

    private static final Pattern FORMAT = Pattern.compile("\\d{11}|\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}");

    public Cpf {
        value = value == null ? "" : value.strip();
        if (!FORMAT.matcher(value).matches()) {
            throw invalid();
        }
        value = value.replaceAll("\\D", "");
        if (value.chars().distinct().count() == 1
                || checkDigit(value, 9) != digitAt(value, 9)
                || checkDigit(value, 10) != digitAt(value, 10)) {
            throw invalid();
        }
    }

    private static int checkDigit(String digits, int length) {
        int sum = 0;
        for (int i = 0; i < length; i++) {
            sum += digitAt(digits, i) * (length + 1 - i);
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    private static int digitAt(String digits, int index) {
        return digits.charAt(index) - '0';
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Informe um CPF válido.");
    }

    /** Masked, so the full number never ends up in a log by accident. */
    @Override
    public String toString() {
        return "***.***.***-" + value.substring(9);
    }
}

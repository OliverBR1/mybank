package com.techoliver.accounts.domain;

import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/** Eight digits plus a check digit (Luhn), so that a typing mistake does not reach someone else's account. */
public record AccountNumber(String value) {

    private static final Pattern FORMAT = Pattern.compile("\\d{9}");

    public AccountNumber {
        value = value == null ? "" : value.strip().replace("-", "");
        if (!FORMAT.matcher(value).matches() || checkDigit(value.substring(0, 8)) != value.charAt(8) - '0') {
            throw new IllegalArgumentException("Informe um número de conta válido.");
        }
    }

    /** Random rather than sequential, so that nobody can list the accounts by counting. */
    public static AccountNumber random(RandomGenerator random) {
        var digits = "%08d".formatted(random.nextInt(100_000_000));
        return new AccountNumber(digits + checkDigit(digits));
    }

    /** Such as 12345678-2. */
    public String formatted() {
        return value.substring(0, 8) + "-" + value.charAt(8);
    }

    private static int checkDigit(String digits) {
        var sum = 0;
        for (var i = 0; i < digits.length(); i++) {
            var digit = digits.charAt(digits.length() - 1 - i) - '0';
            var weighted = i % 2 == 0 ? digit * 2 : digit;
            sum += weighted > 9 ? weighted - 9 : weighted;
        }
        return (10 - sum % 10) % 10;
    }
}

package com.techoliver.accounts.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** @param end first instant after the period */
public record StatementPeriod(Instant start, Instant end) {

    /** Older than any account, and as far as the database needs to look. */
    private static final LocalDate FIRST = LocalDate.of(2000, 1, 1);
    private static final LocalDate LAST = LocalDate.of(9999, 12, 31);

    /** Includes both days. Without one of them, the period is open on that side. */
    public static StatementPeriod of(LocalDate from, LocalDate to, ZoneId zone) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("A data inicial não pode ser depois da final.");
        }
        return new StatementPeriod(within(from, FIRST).atStartOfDay(zone).toInstant(),
                within(to, LAST).plusDays(1).atStartOfDay(zone).toInstant());
    }

    private static LocalDate within(LocalDate date, LocalDate whenMissing) {
        if (date == null) {
            return whenMissing;
        }
        return date.isBefore(FIRST) ? FIRST : date.isAfter(LAST) ? LAST : date;
    }
}

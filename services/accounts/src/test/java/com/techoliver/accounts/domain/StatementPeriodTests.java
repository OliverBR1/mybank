package com.techoliver.accounts.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class StatementPeriodTests {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 29);

    @Test
    void coversTheWholeDayInTheGivenZone() {
        assertThat(StatementPeriod.of(DAY, DAY, BRASILIA)).isEqualTo(new StatementPeriod(
                Instant.parse("2026-12-29T03:00:00Z"), Instant.parse("2026-12-30T03:00:00Z")));
    }

    @Test
    void isOpenOnTheSideWithoutADate() {
        assertThat(StatementPeriod.of(DAY, null, BRASILIA).end()).isAfter(Instant.parse("9999-12-31T00:00:00Z"));
        assertThat(StatementPeriod.of(null, DAY, BRASILIA).start()).isBefore(Instant.parse("2000-01-02T00:00:00Z"));
    }

    @Test
    void limitsDatesThatTheDatabaseCannotStore() {
        assertThat(StatementPeriod.of(LocalDate.MIN, LocalDate.MAX, BRASILIA))
                .isEqualTo(StatementPeriod.of(null, null, BRASILIA));
    }

    @Test
    void refusesAnInvertedPeriod() {
        assertThatIllegalArgumentException().isThrownBy(() -> StatementPeriod.of(DAY, DAY.minusDays(1), BRASILIA));
    }
}

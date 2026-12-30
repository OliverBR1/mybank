package com.techoliver.users.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class RegistrationTests {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);

    @Test
    void normalizesTheData() {
        var registration = Registration.of("  Maria   da Silva ", " Maria@MyBank.test ", "529.982.247-25",
                LocalDate.of(1990, 5, 20), "a-good-password", TODAY);

        assertThat(registration.name().value()).isEqualTo("Maria da Silva");
        assertThat(registration.name().first()).isEqualTo("Maria");
        assertThat(registration.name().last()).isEqualTo("da Silva");
        assertThat(registration.email().value()).isEqualTo("maria@mybank.test");
        assertThat(registration.document().value()).isEqualTo("52998224725");
    }

    @Test
    void reportsEveryInvalidFieldAtOnce() {
        assertThatExceptionOfType(InvalidRegistrationException.class)
                .isThrownBy(() -> Registration.of(null, null, null, null, null, TODAY))
                .satisfies(e -> assertThat(e.errors())
                        .containsOnlyKeys("name", "email", "document", "birthDate", "password"));
    }

    @Test
    void acceptsSomeoneTurning18Today() {
        assertThat(withBirthDate(TODAY.minusYears(18)).birthDate()).isEqualTo("2008-12-29");
    }

    @ParameterizedTest
    @CsvSource({"2008-12-30, 18 anos", "2027-01-01, válida", "1850-01-01, válida"})
    void rejectsOtherBirthDates(LocalDate birthDate, String message) {
        assertThatExceptionOfType(InvalidRegistrationException.class)
                .isThrownBy(() -> withBirthDate(birthDate))
                .satisfies(e -> assertThat(e.errors().get("birthDate")).contains(message));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Maria", "Maria <b>", "Maria 123"})
    void rejectsNamesKeycloakWouldNotAccept(String name) {
        assertThatExceptionOfType(InvalidRegistrationException.class)
                .isThrownBy(() -> Registration.of(name, "maria@mybank.test", "52998224725",
                        LocalDate.of(1990, 5, 20), "a-good-password", TODAY))
                .satisfies(e -> assertThat(e.errors()).containsOnlyKeys("name"));
    }

    @Test
    void neverPrintsThePasswordOrTheFullDocument() {
        assertThat(withBirthDate(LocalDate.of(1990, 5, 20)).toString())
                .doesNotContain("a-good-password", "52998224725");
    }

    private static Registration withBirthDate(LocalDate birthDate) {
        return Registration.of("Maria Silva", "maria@mybank.test", "52998224725", birthDate, "a-good-password", TODAY);
    }
}

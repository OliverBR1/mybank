package com.techoliver.users.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class CpfTests {

    @ParameterizedTest
    @ValueSource(strings = {"529.982.247-25", "52998224725", " 52998224725 "})
    void keepsOnlyTheDigits(String input) {
        assertThat(new Cpf(input).value()).isEqualTo("52998224725");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "52998224724", "52998224735", "11111111111", "5299822472", "529982247250",
            "529-982-247.25", "abc52998224725"})
    void rejectsInvalidNumbers(String input) {
        assertThatIllegalArgumentException().isThrownBy(() -> new Cpf(input));
    }

    @Test
    void toStringIsMasked() {
        assertThat(new Cpf("52998224725")).hasToString("***.***.***-25");
    }
}

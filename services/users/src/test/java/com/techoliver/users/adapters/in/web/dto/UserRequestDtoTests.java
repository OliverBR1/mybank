package com.techoliver.users.adapters.in.web.dto;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class UserRequestDtoTests {

    @Test
    void toStringDoesNotExposePasswordOrDocument() {
        var request = new UserRequestDto("Maria Silva", "maria@mybank.test", "52998224725",
                LocalDate.of(1990, 5, 20), "s3cret-value");

        assertThat(request.toString())
                .contains("Maria Silva")
                .doesNotContain("s3cret-value", "52998224725");
        assertThat(request.toCommand().toString()).doesNotContain("s3cret-value", "52998224725");
    }
}

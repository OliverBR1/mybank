package com.techoliver.accounts.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class AccountTests {

    @Test
    void acceptsTheNumberWithOrWithoutTheDash() {
        assertThat(new AccountNumber("12345674-1")).isEqualTo(new AccountNumber("123456741"));
        assertThat(new AccountNumber("123456741").formatted()).isEqualTo("12345674-1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "1234567", "12345674-2", "12345647-1", "1234567a-1", "1234567410"})
    void refusesAnInvalidNumber(String number) {
        assertThatIllegalArgumentException().isThrownBy(() -> new AccountNumber(number));
    }

    @Test
    void everyRandomNumberIsValid() {
        var random = new Random(1);
        for (var i = 0; i < 10_000; i++) {
            assertThat(AccountNumber.random(random).value()).hasSize(9);
        }
    }

    @Test
    void opensWithTheInitialBalanceExplainedByAnEntry() {
        var account = Account.open(UUID.randomUUID(), "Maria Silva", "maria@mybank.test",
                new AccountNumber("12345674-1"));
        var entry = Entry.initialBalance(account, Instant.EPOCH);

        assertThat(account.balance()).isEqualTo(new BigDecimal("1000.00"));
        assertThat(entry.accountId()).isEqualTo(account.id());
        assertThat(entry.type()).isEqualTo(Entry.Type.CREDIT);
        assertThat(entry.amount()).isEqualTo(account.balance());
    }

    @Test
    void refusesANegativeBalance() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Account(UUID.randomUUID(), UUID.randomUUID(),
                "Maria Silva", "maria@mybank.test", new AccountNumber("12345674-1"), new BigDecimal("-0.01")));
    }
}

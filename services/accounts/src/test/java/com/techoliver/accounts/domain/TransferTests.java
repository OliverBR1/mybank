package com.techoliver.accounts.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class TransferTests {

    private static final Account MARIA = Account.open(UUID.randomUUID(), "Maria Silva", "maria@mybank.test",
            new AccountNumber("12345674-1"));
    private static final Account ANA = Account.open(UUID.randomUUID(), "Ana Souza", "ana@mybank.test",
            new AccountNumber("00000000-0"));

    @Test
    void movesTheAmountAndExplainsItWithOneEntryInEachAccount() {
        var executed = execute(MARIA, ANA, "150.25");
        var transfer = executed.transfer();

        assertThat(executed.source().balance()).isEqualTo(new BigDecimal("849.75"));
        assertThat(executed.destination().balance()).isEqualTo(new BigDecimal("1150.25"));
        assertThat(executed.debit()).isEqualTo(new Entry(executed.debit().id(), MARIA.id(), Entry.Type.DEBIT,
                new BigDecimal("150.25"), Entry.Reason.TRANSFER, transfer.id(), Instant.EPOCH));
        assertThat(executed.credit()).isEqualTo(new Entry(executed.credit().id(), ANA.id(), Entry.Type.CREDIT,
                new BigDecimal("150.25"), Entry.Reason.TRANSFER, transfer.id(), Instant.EPOCH));
    }

    @Test
    void allowsTheWholeBalanceButNotOneCentMore() {
        assertThat(execute(MARIA, ANA, "1000").source().balance()).isEqualTo(new BigDecimal("0.00"));

        assertThatExceptionOfType(InsufficientBalanceException.class)
                .isThrownBy(() -> execute(MARIA, ANA, "1000.01"));
    }

    @Test
    void refusesATransferToTheSameAccount() {
        assertThatExceptionOfType(SameAccountException.class).isThrownBy(() -> execute(MARIA, MARIA, "1"));
    }

    @ParameterizedTest
    @CsvSource({"0.01, 0.01", "10, 10.00", "10.5, 10.50", "10.500, 10.50", "1e2, 100.00"})
    void acceptsAnyWholeNumberOfCents(BigDecimal amount, String expected) {
        assertThat(new TransferAmount(amount).value()).isEqualTo(new BigDecimal(expected));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-1", "0.001", "0.009", "10.005", "100000000000000000", "1e999999999",
            "1e-999999999"})
    void refusesAnInvalidAmount(BigDecimal amount) {
        assertThatIllegalArgumentException().isThrownBy(() -> new TransferAmount(amount));
    }

    @ParameterizedTest
    @CsvSource({"Maria Silva, Maria S.", "Maria da Silva, Maria S.", "José Élis, José É.", "Maria, Maria"})
    void masksTheName(String name, String masked) {
        assertThat(MaskedName.of(name).value()).isEqualTo(masked);
    }

    private static ExecutedTransfer execute(Account source, Account destination, String amount) {
        return ExecutedTransfer.of(source, destination, new TransferAmount(new BigDecimal(amount)),
                UUID.randomUUID(), Instant.EPOCH);
    }
}

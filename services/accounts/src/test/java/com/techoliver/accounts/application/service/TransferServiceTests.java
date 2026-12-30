package com.techoliver.accounts.application.service;

import com.techoliver.accounts.application.port.in.TransferUseCase.Command;
import com.techoliver.accounts.application.port.out.AccountRepository;
import com.techoliver.accounts.application.port.out.TransferRepository;
import com.techoliver.accounts.application.port.out.UnitOfWork;
import com.techoliver.accounts.domain.Account;
import com.techoliver.accounts.domain.AccountNotFoundException;
import com.techoliver.accounts.domain.AccountNumber;
import com.techoliver.accounts.domain.ExecutedTransfer;
import com.techoliver.accounts.domain.IdempotencyKeyReusedException;
import com.techoliver.accounts.domain.InvalidFieldsException;
import com.techoliver.accounts.domain.RecipientNotFoundException;
import com.techoliver.accounts.domain.Transfer;
import com.techoliver.accounts.domain.TransferCompleted;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TransferServiceTests {

    private static final Account MARIA = Account.open(UUID.randomUUID(), "Maria Silva", "maria@mybank.test",
            new AccountNumber("12345674-1"));
    private static final Account ANA = Account.open(UUID.randomUUID(), "Ana Souza", "ana@mybank.test",
            new AccountNumber("00000000-0"));
    private static final UUID KEY = UUID.randomUUID();

    private final AccountRepository accounts = mock();
    private final TransferRepository transfers = mock();
    private final UnitOfWork unitOfWork = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private final TransferService service = new TransferService(accounts, transfers, unitOfWork,
            Clock.fixed(Instant.parse("2026-12-29T12:00:00.123456789Z"), ZoneOffset.UTC));

    @BeforeEach
    void openAccounts() {
        when(accounts.findByUserId(MARIA.userId())).thenReturn(Optional.of(MARIA));
        when(accounts.findByNumber(ANA.number())).thenReturn(Optional.of(ANA));
        when(accounts.lock(Set.of(MARIA.id(), ANA.id()))).thenReturn(Map.of(MARIA.id(), MARIA, ANA.id(), ANA));
    }

    @Test
    void savesTheTransferWithTheEventForBothPeople() {
        var receipt = service.transfer(command("00000000-0", "10"));

        var executed = ArgumentCaptor.forClass(ExecutedTransfer.class);
        var event = ArgumentCaptor.forClass(TransferCompleted.class);
        verify(transfers).save(executed.capture(), event.capture());
        assertThat(receipt.transfer()).isEqualTo(executed.getValue().transfer());
        assertThat(receipt.transfer().createdAt()).isEqualTo("2026-12-29T12:00:00.123456Z");
        assertThat(event.getValue()).isEqualTo(new TransferCompleted(event.getValue().eventId(),
                receipt.transfer().createdAt(), receipt.transfer().id(), new BigDecimal("10.00"),
                new TransferCompleted.Party("Maria Silva", "maria@mybank.test"),
                new TransferCompleted.Party("Ana Souza", "ana@mybank.test")));
    }

    @Test
    void usesTheLockedBalanceInsteadOfTheOneReadBefore() {
        var updated = new Account(MARIA.id(), MARIA.userId(), MARIA.holderName(), MARIA.holderEmail(),
                MARIA.number(), new BigDecimal("50.00"));
        when(accounts.lock(any())).thenReturn(Map.of(MARIA.id(), updated, ANA.id(), ANA));

        service.transfer(command("00000000-0", "10"));

        var executed = ArgumentCaptor.forClass(ExecutedTransfer.class);
        verify(transfers).save(executed.capture(), any());
        assertThat(executed.getValue().source().balance()).isEqualTo(new BigDecimal("40.00"));
    }

    @Test
    void aRepeatedRequestReturnsTheFirstTransfer() {
        var first = previousTransfer("10.00");

        assertThat(service.transfer(command("00000000-0", "10")).transfer()).isEqualTo(first);
        verify(transfers, never()).save(any(), any());
    }

    @Test
    void refusesAKeyAlreadyUsedForSomethingElse() {
        previousTransfer("10.00");

        assertThatExceptionOfType(IdempotencyKeyReusedException.class)
                .isThrownBy(() -> service.transfer(command("00000000-0", "11")));
        verify(transfers, never()).save(any(), any());
    }

    @Test
    void explainsEveryInvalidFieldWithoutTouchingTheAccounts() {
        assertThatExceptionOfType(InvalidFieldsException.class)
                .isThrownBy(() -> service.transfer(command("123", "0")))
                .satisfies(e -> assertThat(e.errors()).containsOnlyKeys("destinationNumber", "amount"));
        verifyNoInteractions(accounts, transfers);
    }

    @Test
    void requiresBothAccounts() {
        when(accounts.findByNumber(ANA.number())).thenReturn(Optional.empty());
        assertThatExceptionOfType(RecipientNotFoundException.class)
                .isThrownBy(() -> service.transfer(command("00000000-0", "10")));

        when(accounts.findByUserId(MARIA.userId())).thenReturn(Optional.empty());
        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.transfer(command("00000000-0", "10")));
    }

    private Transfer previousTransfer(String amount) {
        var transfer = new Transfer(UUID.randomUUID(), MARIA.id(), ANA.id(), new BigDecimal(amount), KEY,
                Instant.EPOCH);
        when(transfers.findByIdempotencyKey(MARIA.id(), KEY)).thenReturn(Optional.of(transfer));
        return transfer;
    }

    private static Command command(String number, String amount) {
        return new Command(MARIA.userId(), KEY, number, new BigDecimal(amount));
    }
}

package com.techoliver.notifications.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationTests {

    private static final TransferCompleted EVENT = new TransferCompleted(UUID.randomUUID(),
            Instant.parse("2026-12-30T01:30:00Z"), new BigDecimal("1234.50"),
            new TransferCompleted.Party("Maria da Silva", "maria@mybank.test"),
            new TransferCompleted.Party("João Souza", "joao@mybank.test"));

    @Test
    void tellsTheSenderWhereTheMoneyWent() {
        var notification = Notification.of(EVENT).getFirst();

        assertThat(notification.to()).isEqualTo("maria@mybank.test");
        assertThat(notification.subject()).isEqualTo("Você transferiu R$ 1.234,50");
        // The day in Brasília, which is still the 29th.
        assertThat(notification.body()).startsWith("Olá, Maria!").contains(
                "Sua transferência de R$ 1.234,50 para João S. foi concluída em 29/12/2026 às 22:30 "
                        + "(horário de Brasília).");
    }

    @Test
    void tellsTheRecipientWhereTheMoneyCameFrom() {
        var notification = Notification.of(EVENT).getLast();

        assertThat(notification.to()).isEqualTo("joao@mybank.test");
        assertThat(notification.subject()).isEqualTo("Você recebeu R$ 1.234,50");
        assertThat(notification.body()).startsWith("Olá, João!").contains(
                "Você recebeu uma transferência de R$ 1.234,50 de Maria S. em 29/12/2026 às 22:30 "
                        + "(horário de Brasília).");
    }

    @Test
    void neverShowsTheFullNameOrTheEmailOfTheOtherPerson() {
        assertThat(Notification.of(EVENT).getFirst().body()).doesNotContain("Souza", "joao@mybank.test");
        assertThat(Notification.of(EVENT).getLast().body()).doesNotContain("Silva", "maria@mybank.test");
    }

    @Test
    void hasAnIdThatOnlyDependsOnTheEventAndThePerson() {
        var ids = Notification.of(EVENT).stream().map(Notification::id).toList();

        assertThat(ids).doesNotHaveDuplicates()
                .isEqualTo(Notification.of(EVENT).stream().map(Notification::id).toList());
    }
}

package com.techoliver.notifications.domain;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * An e-mail about a transfer. It shows the other person's name only in part, as the site does.
 *
 * @param id the same whenever the event is repeated, and different for each of the two people
 */
public record Notification(String id, String to, String subject, String body) {

    private static final Locale BRAZIL = Locale.of("pt", "BR");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter
            .ofPattern("dd/MM/yyyy 'às' HH:mm '(horário de Brasília)'")
            .withZone(ZoneId.of("America/Sao_Paulo"));

    /** One for who sent the money and one for who received it. */
    public static List<Notification> of(TransferCompleted event) {
        var amount = "R$ " + new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(BRAZIL))
                .format(event.amount());
        var when = DATE_TIME.format(event.occurredAt());
        var sender = event.sender();
        var recipient = event.recipient();
        return List.of(
                new Notification(event.eventId() + "#sender", sender.email(),
                        "Você transferiu " + amount,
                        body(sender, "Sua transferência de %s para %s foi concluída em %s."
                                .formatted(amount, MaskedName.of(recipient.name()).value(), when))),
                new Notification(event.eventId() + "#recipient", recipient.email(),
                        "Você recebeu " + amount,
                        body(recipient, "Você recebeu uma transferência de %s de %s em %s."
                                .formatted(amount, MaskedName.of(sender.name()).value(), when))));
    }

    private static String body(TransferCompleted.Party reader, String message) {
        return """
                Olá, %s!

                %s

                O valor já aparece no seu extrato.

                MyBank
                """.formatted(reader.name().strip().split("\\s+")[0], message);
    }
}

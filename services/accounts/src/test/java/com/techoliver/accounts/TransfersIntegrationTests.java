package com.techoliver.accounts;

import com.techoliver.accounts.application.port.in.OpenAccountUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import software.amazon.awssdk.services.sqs.model.Message;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class TransfersIntegrationTests extends IntegrationTest {

    private static final JsonMapper JSON = new JsonMapper();
    private static final List<Message> EVENTS = Collections.synchronizedList(new ArrayList<>());

    @Autowired
    private OpenAccountUseCase openAccount;

    @Test
    void movesTheMoneyAndShowsItInBothStatements() {
        var maria = open("Maria da Silva");
        var ana = open("Ana Souza");

        var recipient = get("/accounts/recipients/" + number(ana), token(maria));
        assertThat(recipient.getStatusCode().value()).isEqualTo(200);
        assertThat(recipient.getBody()).isEqualTo(Map.of("number", number(ana), "holderName", "Ana S."));

        var receipt = transfer(maria, UUID.randomUUID(), number(ana), "150.25");

        assertThat(receipt.getStatusCode().value()).isEqualTo(201);
        assertThat(receipt.getBody()).containsOnlyKeys("id", "destinationNumber", "recipientName", "amount",
                        "createdAt")
                .containsEntry("destinationNumber", number(ana)).containsEntry("recipientName", "Ana S.")
                .containsEntry("amount", 150.25);
        assertThat(balance(maria)).isEqualByComparingTo("849.75");
        assertThat(balance(ana)).isEqualByComparingTo("1150.25");
        assertThat(statement(maria, "").getFirst()).containsEntry("type", "DEBIT")
                .containsEntry("reason", "TRANSFER").containsEntry("amount", 150.25)
                .containsEntry("counterpartName", "Ana S.")
                .containsEntry("createdAt", receipt.getBody().get("createdAt"));
        assertThat(statement(ana, "").getFirst()).containsEntry("type", "CREDIT")
                .containsEntry("reason", "TRANSFER").containsEntry("amount", 150.25)
                .containsEntry("counterpartName", "Maria S.");
        assertThat(statement(ana, "").getLast()).containsEntry("reason", "INITIAL_BALANCE")
                .containsEntry("counterpartName", null);
    }

    @Test
    void publishesTheEventInTheFormatAgreedWithTheOtherServices(CapturedOutput output) throws IOException {
        var maria = open("Maria Silva");
        var ana = open("Ana Souza");

        var receipt = transfer(maria, UUID.randomUUID(), number(ana), "10.50");
        var transferId = (String) receipt.getBody().get("id");
        var message = eventsFor(transferId).getFirst();

        var event = JSON.readValue(message.body(), Map.class);
        // The notifications Lambda will check that it can read the same example.
        var example = JSON.readValue(Files.readString(Path.of("../../contracts/transfer-completed.json")), Map.class);
        assertThat(event.keySet()).isEqualTo(example.keySet());
        assertThat(((Map<?, ?>) event.get("sender")).keySet())
                .isEqualTo(((Map<?, ?>) example.get("sender")).keySet());
        assertThat(message.body()).contains("\"amount\":10.50");
        assertThat(event).containsEntry("occurredAt", receipt.getBody().get("createdAt"))
                .containsEntry("sender", Map.of("name", "Maria Silva", "email", maria + "@mybank.test"))
                .containsEntry("recipient", Map.of("name", "Ana Souza", "email", ana + "@mybank.test"));
        assertThat(message.messageAttributes().get("eventType").stringValue()).isEqualTo("TransferCompleted");
        assertThat(message.messageAttributes().get("correlationId").stringValue())
                .isEqualTo(receipt.getHeaders().getFirst("X-Correlation-Id"));
        assertThat(output).doesNotContain("Maria Silva", "Ana Souza", "@mybank.test");
    }

    @Test
    void aDoubleClickTransfersOnlyOnce() throws Exception {
        var maria = open("Maria Silva");
        var ana = open("Ana Souza");
        var numberOfAna = number(ana);
        var key = UUID.randomUUID();

        var receipts = simultaneously(IntStream.range(0, 8)
                .<Callable<ResponseEntity<Map<String, Object>>>>mapToObj(
                        i -> () -> transfer(maria, key, numberOfAna, "100")).toList());

        assertThat(receipts).allSatisfy(receipt -> {
            assertThat(receipt.getStatusCode().value()).isEqualTo(201);
            assertThat(receipt.getBody()).isEqualTo(receipts.getFirst().getBody());
        });
        assertThat(balance(maria)).isEqualByComparingTo("900");
        assertThat(balance(ana)).isEqualByComparingTo("1100");
        assertThat(eventsFor((String) receipts.getFirst().getBody().get("id"))).hasSize(1);
    }

    @Test
    void aKeyBelongsToASingleTransferOfEachPerson() {
        var maria = open("Maria Silva");
        var ana = open("Ana Souza");
        var key = UUID.randomUUID();
        transfer(maria, key, number(ana), "10");

        var otherAmount = transfer(maria, key, number(ana), "20");
        var otherPerson = transfer(ana, key, number(maria), "5");

        assertRefused(otherAmount, 422, "já foi usado");
        assertThat(otherPerson.getStatusCode().value()).isEqualTo(201);
        assertThat(balance(maria)).isEqualByComparingTo("995");
    }

    @Test
    void simultaneousTransfersNeverSpendMoreThanTheBalance() throws Exception {
        var maria = open("Maria Silva");
        var ana = open("Ana Souza");
        var numberOfAna = number(ana);

        var statuses = simultaneously(IntStream.range(0, 20).<Callable<Integer>>mapToObj(i -> () ->
                transfer(maria, UUID.randomUUID(), numberOfAna, "150").getStatusCode().value()).toList());

        assertThat(statuses).filteredOn(status -> status == 201).hasSize(6);
        assertThat(statuses).filteredOn(status -> status == 422).hasSize(14);
        assertThat(balance(maria)).isEqualByComparingTo("100");
        assertThat(balance(ana)).isEqualByComparingTo("1900");
        assertBalancesMatchEntries(maria, ana);
    }

    /** Would end in a deadlock if each transfer locked its own source first. */
    @Test
    void oppositeTransfersDoNotBlockEachOther() throws Exception {
        var maria = open("Maria Silva");
        var ana = open("Ana Souza");
        var numberOfMaria = number(maria);
        var numberOfAna = number(ana);

        var statuses = simultaneously(IntStream.range(0, 40).<Callable<Integer>>mapToObj(i -> () -> (i % 2 == 0
                ? transfer(maria, UUID.randomUUID(), numberOfAna, "2")
                : transfer(ana, UUID.randomUUID(), numberOfMaria, "1")).getStatusCode().value()).toList());

        assertThat(statuses).containsOnly(201);
        assertThat(balance(maria)).isEqualByComparingTo("980");
        assertThat(balance(ana)).isEqualByComparingTo("1020");
        assertBalancesMatchEntries(maria, ana);
    }

    @Test
    void refusesWhatTheRulesDoNotAllow() {
        var maria = open("Maria Silva");
        var ana = open("Ana Souza");

        assertRefused(transfer(maria, UUID.randomUUID(), number(ana), "1000.01"), 422, "saldo não é suficiente");
        assertRefused(transfer(maria, UUID.randomUUID(), number(maria), "1"), 422, "diferente da sua");
        assertRefused(transfer(maria, UUID.randomUUID(), unusedNumber(), "1"), 404, "Não existe uma conta");
        assertRefused(transfer(UUID.randomUUID(), UUID.randomUUID(), number(ana), "1"), 404, "sendo aberta");
        assertRefused(get("/accounts/recipients/" + unusedNumber(), token(maria)), 404, "Não existe uma conta");

        var invalid = transfer(maria, UUID.randomUUID(), "123", "0.001");
        assertRefused(invalid, 400, "Verifique os campos");
        assertThat((Map<?, ?>) invalid.getBody().get("errors")).hasSize(2);
        assertThat(get("/accounts/recipients/123", token(maria)).getStatusCode().value()).isEqualTo(400);

        assertThat(transfer(maria, null, number(ana), "1").getStatusCode().value()).isEqualTo(400);
        assertThat(balance(maria)).isEqualByComparingTo("1000");
        assertThat(balance(ana)).isEqualByComparingTo("1000");
    }

    @Test
    void savesNothingWhenTheEventCannotBeStored() {
        var maria = open("Maria Silva");
        var ana = open("Ana Souza");

        jdbc.sql("ALTER TABLE outbox RENAME TO outbox_away").update();
        try {
            assertThat(transfer(maria, UUID.randomUUID(), number(ana), "10").getStatusCode().value()).isEqualTo(500);
        } finally {
            jdbc.sql("ALTER TABLE outbox_away RENAME TO outbox").update();
        }

        assertThat(balance(maria)).isEqualByComparingTo("1000");
        assertThat(balance(ana)).isEqualByComparingTo("1000");
        assertBalancesMatchEntries(maria, ana);
    }

    @Test
    void transfersCannotBeChangedOrDeleted() {
        transfer(open("Maria Silva"), UUID.randomUUID(), number(open("Ana Souza")), "10");

        assertThatThrownBy(() -> jdbc.sql("UPDATE transfers SET amount = 1").update())
                .hasMessageContaining("transfers are immutable");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM transfers").update())
                .hasMessageContaining("transfers are immutable");
    }

    @Test
    void splitsTheStatementIntoPages() {
        var maria = open("Maria Silva");
        var numberOfAna = number(open("Ana Souza"));
        for (var amount = 1; amount <= 4; amount++) {
            transfer(maria, UUID.randomUUID(), numberOfAna, String.valueOf(amount));
        }

        var first = get("/accounts/me/statement?size=2", token(maria)).getBody();
        assertThat(first).containsEntry("page", 0).containsEntry("size", 2)
                .containsEntry("totalItems", 5).containsEntry("totalPages", 3);
        assertThat(amounts(maria, "?size=2")).containsExactly("4.0", "3.0");
        assertThat(amounts(maria, "?size=2&page=1")).containsExactly("2.0", "1.0");
        assertThat(amounts(maria, "?size=2&page=2")).containsExactly("1000.0");
        assertThat(amounts(maria, "?size=2&page=3")).isEmpty();
    }

    @Test
    void filtersTheStatementByDaysInBrasilia() {
        var maria = open("Maria Silva");
        // 23:59:59 on 9 March, midnight on the 10th, 23:59:59 on the 10th and midnight on the 11th
        addEntry(maria, "1", "2020-03-10T02:59:59Z");
        addEntry(maria, "2", "2020-03-10T03:00:00Z");
        addEntry(maria, "3", "2020-03-11T02:59:59Z");
        addEntry(maria, "4", "2020-03-11T03:00:00Z");

        assertThat(amounts(maria, "?from=2020-03-10&to=2020-03-10")).containsExactly("3.0", "2.0");
        assertThat(amounts(maria, "?to=2020-03-09")).containsExactly("1.0");
        assertThat(amounts(maria, "?from=2020-03-11")).containsExactly("1000.0", "4.0");
        assertThat(amounts(maria, "")).hasSize(5);
    }

    @Test
    void refusesAnInvalidStatementRequest() {
        var token = token(open("Maria Silva"));

        var invalid = get("/accounts/me/statement?from=2026-12-29&to=2026-12-28&page=-1&size=101", token);
        assertRefused(invalid, 400, "Verifique os campos");
        assertThat((Map<?, ?>) invalid.getBody().get("errors")).hasSize(3);
        assertThat(get("/accounts/me/statement?size=0", token).getStatusCode().value()).isEqualTo(400);
        assertThat(get("/accounts/me/statement?from=29/12/2026", token).getStatusCode().value()).isEqualTo(400);
        assertRefused(get("/accounts/me/statement", token(UUID.randomUUID())), 404, "sendo aberta");
    }

    @Test
    void requiresAValidToken() {
        assertThat(get("/accounts/me/statement", null).getStatusCode().value()).isEqualTo(401);
        assertThat(get("/accounts/recipients/12345674-1", null).getStatusCode().value()).isEqualTo(401);
        assertThat(HTTP.post().uri(url("/accounts/me/transfers"))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("destinationNumber", "12345674-1", "amount", 1))
                .retrieve().toBodilessEntity().getStatusCode().value()).isEqualTo(401);
    }

    private UUID open(String name) {
        var userId = UUID.randomUUID();
        openAccount.open(new OpenAccountUseCase.Command(userId, name, userId + "@mybank.test"));
        return userId;
    }

    @SuppressWarnings("unchecked")
    private ResponseEntity<Map<String, Object>> transfer(UUID userId, UUID key, String number, String amount) {
        return (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) HTTP.post()
                .uri(url("/accounts/me/transfers"))
                .headers(headers -> {
                    headers.setBearerAuth(token(userId));
                    if (key != null) {
                        headers.set("Idempotency-Key", key.toString());
                    }
                })
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("destinationNumber", number, "amount", new BigDecimal(amount)))
                .retrieve().toEntity(Map.class);
    }

    private String number(UUID userId) {
        return (String) currentAccount(userId).getBody().get("number");
    }

    /** Valid, but outside what these tests open: the chance of a random account having it is negligible. */
    private static String unusedNumber() {
        return "12345674-1";
    }

    private BigDecimal balance(UUID userId) {
        return jdbc.sql("SELECT balance FROM accounts WHERE user_id = ?").param(userId)
                .query(BigDecimal.class).single();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> statement(UUID userId, String query) {
        return (List<Map<String, Object>>) get("/accounts/me/statement" + query, token(userId)).getBody()
                .get("items");
    }

    private List<String> amounts(UUID userId, String query) {
        return statement(userId, query).stream().map(item -> String.valueOf(item.get("amount"))).toList();
    }

    private void addEntry(UUID userId, String amount, String createdAt) {
        jdbc.sql("""
                        INSERT INTO entries (id, account_id, type, amount, reason, created_at)
                        SELECT ?, id, 'CREDIT', ?, 'INITIAL_BALANCE', ? FROM accounts WHERE user_id = ?
                        """)
                .params(UUID.randomUUID(), new BigDecimal(amount), OffsetDateTime.parse(createdAt), userId).update();
    }

    private void assertBalancesMatchEntries(UUID... userIds) {
        for (var userId : userIds) {
            var sum = jdbc.sql("""
                            SELECT sum(CASE type WHEN 'CREDIT' THEN e.amount ELSE -e.amount END)
                            FROM entries e JOIN accounts a ON a.id = e.account_id WHERE a.user_id = ?
                            """).param(userId).query(BigDecimal.class).single();
            assertThat(sum).isEqualByComparingTo(balance(userId));
        }
    }

    private static void assertRefused(ResponseEntity<Map<String, Object>> response, int status, String detail) {
        assertThat(response.getStatusCode().value()).isEqualTo(status);
        assertThat((String) response.getBody().get("detail")).contains(detail);
    }

    /** Waits for the first event about this transfer, then a little longer for repetitions. */
    private static List<Message> eventsFor(String transferId) {
        await().atMost(Duration.ofSeconds(30)).until(() -> !received(transferId).isEmpty());
        return received(transferId);
    }

    private static List<Message> received(String transferId) {
        EVENTS.addAll(SQS.receiveMessage(request -> request.queueUrl(TRANSFER_COMPLETED_QUEUE_URL)
                .maxNumberOfMessages(10).waitTimeSeconds(2).messageAttributeNames("All")).messages());
        return EVENTS.stream().filter(message -> message.body().contains(transferId)).toList();
    }

    /**
     * Starts every call at the same instant, in its own threads: the service runs in this process and may need
     * the common pool.
     */
    private static <T> List<T> simultaneously(List<Callable<T>> calls) throws Exception {
        var ready = new CountDownLatch(calls.size());
        try (var threads = Executors.newFixedThreadPool(calls.size())) {
            var results = calls.stream().map(call -> threads.submit(() -> {
                ready.countDown();
                ready.await();
                return call.call();
            })).toList();
            var values = new ArrayList<T>();
            for (var result : results) {
                values.add(result.get());
            }
            return values;
        }
    }
}

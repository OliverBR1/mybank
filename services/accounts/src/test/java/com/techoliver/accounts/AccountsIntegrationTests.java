package com.techoliver.accounts;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.system.CapturedOutput;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class AccountsIntegrationTests extends IntegrationTest {

    @Test
    void opensAnAccountFromTheEventAgreedWithTheUsersService(CapturedOutput output) throws IOException {
        // The same example is checked by the users service.
        send(Files.readString(Path.of("../../contracts/user-registered.json")));

        var userId = UUID.fromString("8d06d657-3c37-4d79-bdb9-11ba8f9647df");
        awaitAccount(userId);
        var account = currentAccount(userId);

        assertThat(account.getStatusCode().value()).isEqualTo(200);
        assertThat(account.getBody()).containsOnlyKeys("number", "holderName", "balance")
                .containsEntry("holderName", "Maria Silva").containsEntry("balance", 1000.00);
        assertThat((String) account.getBody().get("number")).matches("\\d{8}-\\d");
        assertThat(jdbc.sql("SELECT type || ' ' || amount || ' ' || reason FROM entries e JOIN accounts a "
                + "ON a.id = e.account_id WHERE user_id = ?").param(userId).query(String.class).list())
                .containsExactly("CREDIT 1000.00 INITIAL_BALANCE");
        await().untilAsserted(() -> assertThat(output).contains("test-correlation"));
        assertThat(output).doesNotContain("maria@mybank.test", "Maria Silva");
    }

    @Test
    void aRepeatedEventDoesNotOpenAnotherAccount(CapturedOutput output) {
        var userId = UUID.randomUUID();
        for (var i = 0; i < 5; i++) {
            send(event(userId));
        }

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(output.getOut().split("Ignored the repeated event", -1)).hasSize(5));

        assertThat(count("accounts WHERE user_id = '" + userId + "'")).isEqualTo(1);
        assertThat(count("entries e JOIN accounts a ON a.id = e.account_id WHERE user_id = '" + userId + "'"))
                .isEqualTo(1);
    }

    @Test
    void aBrokenMessageGoesToTheDlqWithoutBlockingTheOthers() {
        send("not json");
        var incomplete = "{\"eventId\":\"" + UUID.randomUUID() + "\"}";
        send(incomplete);
        var userId = UUID.randomUUID();
        send(event(userId));

        awaitAccount(userId);
        var dead = new HashSet<String>();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            SQS.receiveMessage(request -> request.queueUrl(USER_REGISTERED_DLQ_URL).maxNumberOfMessages(10))
                    .messages().forEach(message -> dead.add(message.body()));
            assertThat(dead).containsExactlyInAnyOrder("not json", incomplete);
        });
    }

    @Test
    void entriesCannotBeChangedOrDeleted() {
        var userId = UUID.randomUUID();
        send(event(userId));
        awaitAccount(userId);

        assertThatThrownBy(() -> jdbc.sql("UPDATE entries SET amount = 1").update())
                .hasMessageContaining("entries are immutable");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM entries").update())
                .hasMessageContaining("entries are immutable");
    }

    @Test
    void explainsThatTheAccountIsNotOpenYet() {
        var response = currentAccount(UUID.randomUUID());

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat((String) response.getBody().get("detail")).contains("ainda está sendo aberta");
    }

    @Test
    void requiresAValidToken() {
        assertThat(get("/accounts/me", null).getStatusCode().value()).isEqualTo(401);
        assertThat(get("/accounts/me", token(UUID.randomUUID(), "http://other-issuer")).getStatusCode().value())
                .isEqualTo(401);
        assertThat(get("/actuator/health/readiness", null).getStatusCode().value()).isEqualTo(200);
    }

    private void awaitAccount(UUID userId) {
        await().atMost(Duration.ofSeconds(20)).until(() ->
                count("accounts WHERE user_id = '" + userId + "'") == 1);
    }

    private static String event(UUID userId) {
        return """
                {"eventId":"%s","occurredAt":"2026-12-29T12:00:00Z","userId":"%s",
                 "name":"Ana Souza","email":"ana@mybank.test"}""".formatted(UUID.randomUUID(), userId);
    }

    private static void send(String body) {
        SQS.sendMessage(request -> request.queueUrl(USER_REGISTERED_QUEUE_URL).messageBody(body)
                .messageAttributes(Map.of(
                        "correlationId", MessageAttributeValue.builder().dataType("String")
                                .stringValue("test-correlation").build())));
    }
}

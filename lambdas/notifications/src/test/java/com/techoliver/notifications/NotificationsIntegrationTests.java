package com.techoliver.notifications;

import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse.BatchItemFailure;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.techoliver.notifications.adapters.in.sqs.TransferCompletedHandler;
import com.techoliver.notifications.adapters.out.dynamodb.DynamoDbSentNotifications;
import com.techoliver.notifications.adapters.out.email.SmtpEmailSender;
import com.techoliver.notifications.application.service.NotifyTransferService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Sends real e-mails to Mailpit and uses an emulated DynamoDB. infra/verify-notifications.sh tests the queue. */
class NotificationsIntegrationTests {

    // Keep the versions in sync with infra/compose.yaml.
    private static final GenericContainer<?> FLOCI = new GenericContainer<>("floci/floci:2.7.0")
            .withExposedPorts(4566).waitingFor(Wait.forListeningPort());
    private static final GenericContainer<?> MAILPIT = new GenericContainer<>("axllent/mailpit:v1.35.1")
            .withExposedPorts(1025, 8025).waitingFor(Wait.forHttp("/readyz").forPort(8025));

    private static final String TABLE = "notifications-sent";
    private static final JsonMapper JSON = new JsonMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static DynamoDbClient dynamoDb;

    private final PrintStream console = System.out;
    private final ByteArrayOutputStream output = new ByteArrayOutputStream();

    @BeforeAll
    static void start() {
        Startables.deepStart(FLOCI, MAILPIT).join();
        dynamoDb = DynamoDbClient.builder().region(Region.US_EAST_1)
                .endpointOverride(URI.create("http://localhost:" + FLOCI.getMappedPort(4566)))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .httpClientBuilder(UrlConnectionHttpClient.builder()).build();
        dynamoDb.createTable(table -> table.tableName(TABLE).billingMode(BillingMode.PAY_PER_REQUEST)
                .keySchema(KeySchemaElement.builder().attributeName("id").keyType(KeyType.HASH).build())
                .attributeDefinitions(AttributeDefinition.builder().attributeName("id")
                        .attributeType(ScalarAttributeType.S).build()));
    }

    @BeforeEach
    void captureTheLog() throws Exception {
        mailpit("DELETE", "/api/v1/messages");
        System.setOut(new PrintStream(output, true, StandardCharsets.UTF_8));
    }

    @AfterEach
    void restoreTheConsole() {
        System.setOut(console);
    }

    @Test
    void readsTheEventAgreedWithTheAccountsServiceAndEmailsBothPeople() throws Exception {
        // The same example is checked by the accounts service.
        var example = Files.readString(Path.of("../../contracts/transfer-completed.json"));

        assertThat(handle(MAILPIT.getMappedPort(1025), message("1", example))).isEmpty();

        var toMaria = emailTo("maria@mybank.test");
        assertThat(toMaria.at("/From/Address").asString()).isEqualTo("nao-responda@mybank.test");
        assertThat(toMaria.at("/Subject").asString()).isEqualTo("Você transferiu R$ 150,00");
        assertThat(toMaria.at("/Text").asString()).contains("Olá, Maria!", "para João S.", "29/12/2026 às 09:00");
        assertThat(emailTo("joao@mybank.test").at("/Text").asString()).contains("Olá, João!", "de Maria S.");
        assertThat(output.toString(StandardCharsets.UTF_8))
                .contains("\"correlationId\":\"test-correlation\"", "Sent 2 e-mails")
                .doesNotContain("Maria", "João", "@mybank.test");
    }

    @Test
    void aRepeatedEventSendsNothing() throws Exception {
        var event = event();

        handle(MAILPIT.getMappedPort(1025), message("1", event), message("2", event));
        handle(MAILPIT.getMappedPort(1025), message("3", event));

        assertThat(mailpit("GET", "/api/v1/messages").at("/total").asInt()).isEqualTo(2);
        var sent = dynamoDb.scan(request -> request.tableName(TABLE)).items();
        assertThat(sent).allSatisfy(item -> assertThat(item).containsKeys("id", "expiresAt"));
    }

    @Test
    void onlyTheBrokenMessagesOfABatchComeBack() throws Exception {
        assertThat(handle(MAILPIT.getMappedPort(1025), message("broken", "not json"), message("good", event()),
                message("incomplete", "{\"eventId\":\"" + UUID.randomUUID() + "\"}")))
                .containsExactly("broken", "incomplete");

        assertThat(mailpit("GET", "/api/v1/messages").at("/total").asInt()).isEqualTo(2);
    }

    @Test
    void tryingAgainWorksOnceTheMailServerIsBack() throws Exception {
        var event = event();
        var closedPort = 1;

        assertThat(handle(closedPort, message("1", event))).containsExactly("1");
        assertThat(output.toString(StandardCharsets.UTF_8)).contains("\"level\":\"ERROR\"")
                .doesNotContain("@mybank.test");
        assertThat(handle(MAILPIT.getMappedPort(1025), message("1", event))).isEmpty();

        assertThat(mailpit("GET", "/api/v1/messages").at("/total").asInt()).isEqualTo(2);
    }

    private static List<String> handle(int smtpPort, SQSEvent.SQSMessage... messages) {
        var emails = new SmtpEmailSender("localhost", smtpPort, "nao-responda@mybank.test");
        var sent = new DynamoDbSentNotifications(dynamoDb, TABLE, Clock.systemUTC());
        var batch = new SQSEvent();
        batch.setRecords(List.of(messages));
        return new TransferCompletedHandler(new NotifyTransferService(emails, sent)).handle(batch)
                .getBatchItemFailures().stream().map(BatchItemFailure::getItemIdentifier).toList();
    }

    private static SQSEvent.SQSMessage message(String id, String body) {
        var correlationId = new SQSEvent.MessageAttribute();
        correlationId.setStringValue("test-correlation");
        var message = new SQSEvent.SQSMessage();
        message.setMessageId(id);
        message.setBody(body);
        message.setMessageAttributes(Map.of("correlationId", correlationId));
        return message;
    }

    private static String event() {
        return """
                {"eventId":"%s","occurredAt":"2026-12-29T12:00:00Z","transferId":"%s","amount":10.50,
                 "sender":{"name":"Ana Souza","email":"ana@mybank.test"},
                 "recipient":{"name":"Rui Costa","email":"rui@mybank.test"}}"""
                .formatted(UUID.randomUUID(), UUID.randomUUID());
    }

    private static JsonNode emailTo(String address) throws Exception {
        var found = mailpit("GET", "/api/v1/search?query=to:" + address).at("/messages");
        assertThat(found).hasSize(1);
        return mailpit("GET", "/api/v1/message/" + found.get(0).at("/ID").asString());
    }

    private static JsonNode mailpit(String method, String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + MAILPIT.getMappedPort(8025) + path))
                .method(method, HttpRequest.BodyPublishers.noBody()).build();
        var body = HTTP.send(request, HttpResponse.BodyHandlers.ofString()).body();
        return body.startsWith("{") ? JSON.readTree(body) : JSON.nullNode();
    }
}

package com.techoliver.accounts;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/** Runs the service against a real PostgreSQL and an emulated SQS. The identity provider is a stub. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class AccountsIntegrationTests {

    // Keep the versions in sync with infra/compose.yaml.
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.7-alpine");
    private static final GenericContainer<?> FLOCI = new GenericContainer<>("floci/floci:2.7.0")
            .withExposedPorts(4566).waitingFor(Wait.forListeningPort());

    private static final String QUEUE = "accounts-user-registered";

    private static HttpServer identityProvider;
    private static RSAKey key;
    private static SqsClient sqs;
    private static String queueUrl;
    private static String dlqUrl;

    @LocalServerPort
    private int port;
    @Autowired
    private JdbcClient jdbc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", AccountsIntegrationTests::issuer);
        registry.add("mybank.aws.endpoint", AccountsIntegrationTests::awsEndpoint);
    }

    @BeforeAll
    static void start() throws Exception {
        startIdentityProvider();
        Startables.deepStart(POSTGRES, FLOCI).join();
        sqs = SqsClient.builder().region(Region.US_EAST_1).endpointOverride(URI.create(awsEndpoint()))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .build();
        dlqUrl = sqs.createQueue(request -> request.queueName(QUEUE + "-dlq")).queueUrl();
        var dlqArn = sqs.getQueueAttributes(request -> request.queueUrl(dlqUrl)
                .attributeNames(QueueAttributeName.QUEUE_ARN)).attributes().get(QueueAttributeName.QUEUE_ARN);
        // Faster than the real queue, which waits 30 s and gives up after five attempts.
        queueUrl = sqs.createQueue(request -> request.queueName(QUEUE).attributes(Map.of(
                QueueAttributeName.VISIBILITY_TIMEOUT, "1",
                QueueAttributeName.REDRIVE_POLICY,
                "{\"deadLetterTargetArn\":\"" + dlqArn + "\",\"maxReceiveCount\":\"2\"}"))).queueUrl();
    }

    @AfterAll
    static void stop() {
        identityProvider.stop(0);
        sqs.close();
    }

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
            sqs.receiveMessage(request -> request.queueUrl(dlqUrl).maxNumberOfMessages(10)).messages()
                    .forEach(message -> dead.add(message.body()));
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
    void requiresAValidToken() throws Exception {
        assertThat(get("/accounts/me", null).getStatusCode().value()).isEqualTo(401);
        assertThat(get("/accounts/me", token(UUID.randomUUID(), "http://other-issuer")).getStatusCode().value())
                .isEqualTo(401);
        assertThat(get("/actuator/health/readiness", null).getStatusCode().value()).isEqualTo(200);
    }

    private void awaitAccount(UUID userId) {
        await().atMost(Duration.ofSeconds(20)).until(() ->
                count("accounts WHERE user_id = '" + userId + "'") == 1);
    }

    private int count(String from) {
        return jdbc.sql("SELECT count(*) FROM " + from).query(Integer.class).single();
    }

    private static String event(UUID userId) {
        return """
                {"eventId":"%s","occurredAt":"2026-12-29T12:00:00Z","userId":"%s",
                 "name":"Ana Souza","email":"ana@mybank.test"}""".formatted(UUID.randomUUID(), userId);
    }

    private static void send(String body) {
        sqs.sendMessage(request -> request.queueUrl(queueUrl).messageBody(body).messageAttributes(Map.of(
                "correlationId", MessageAttributeValue.builder().dataType("String")
                        .stringValue("test-correlation").build())));
    }

    private ResponseEntity<Map<String, Object>> currentAccount(UUID userId) {
        try {
            return get("/accounts/me", token(userId, issuer()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private ResponseEntity<Map<String, Object>> get(String path, String token) {
        return (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) RestClient.builder()
                .defaultStatusHandler(status -> true, (request, response) -> { }).build()
                .get().uri("http://localhost:" + port + path)
                .headers(headers -> {
                    if (token != null) {
                        headers.setBearerAuth(token);
                    }
                }).retrieve().toEntity(Map.class);
    }

    private static String token(UUID userId, String issuer) throws Exception {
        var token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                new JWTClaimsSet.Builder().subject(userId.toString()).issuer(issuer)
                        .expirationTime(Date.from(Instant.now().plusSeconds(60))).build());
        token.sign(new RSASSASigner(key));
        return token.serialize();
    }

    /** Publishes the discovery document and the public key, as Keycloak does. */
    private static void startIdentityProvider() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("test").generate();
        identityProvider = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        answer("/realms/mybank/.well-known/openid-configuration",
                "{\"issuer\":\"%s\",\"jwks_uri\":\"%s/certs\"}".formatted(issuer(), issuer()));
        answer("/realms/mybank/certs", new JWKSet(key.toPublicJWK()).toString());
        identityProvider.start();
    }

    private static void answer(String path, String body) {
        identityProvider.createContext(path, exchange -> {
            var bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private static String issuer() {
        return "http://localhost:" + identityProvider.getAddress().getPort() + "/realms/mybank";
    }

    private static String awsEndpoint() {
        return "http://localhost:" + FLOCI.getMappedPort(4566);
    }
}

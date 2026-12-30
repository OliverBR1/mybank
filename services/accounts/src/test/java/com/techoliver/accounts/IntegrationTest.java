package com.techoliver.accounts;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

/**
 * Runs the service against a real PostgreSQL and an emulated SNS and SQS. The identity provider is a stub.
 * Every test class shares the same containers and the same running service.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
abstract class IntegrationTest {

    // Keep the versions in sync with infra/compose.yaml.
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.7-alpine");
    private static final GenericContainer<?> FLOCI = new GenericContainer<>("floci/floci:2.7.0")
            .withExposedPorts(4566).waitingFor(Wait.forListeningPort());

    static final RestClient HTTP = RestClient.builder()
            .defaultStatusHandler(status -> true, (request, response) -> { }).build();

    private static final RSAKey KEY;
    private static final HttpServer IDENTITY_PROVIDER;
    static final SqsClient SQS;
    static final String USER_REGISTERED_QUEUE_URL;
    static final String USER_REGISTERED_DLQ_URL;
    /** Receives everything the service publishes about transfers. */
    static final String TRANSFER_COMPLETED_QUEUE_URL;

    static {
        try {
            KEY = new RSAKeyGenerator(2048).keyID("test").generate();
            IDENTITY_PROVIDER = startIdentityProvider();
        } catch (JOSEException | IOException e) {
            throw new IllegalStateException(e);
        }
        Startables.deepStart(POSTGRES, FLOCI).join();

        var credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"));
        SQS = SqsClient.builder().region(Region.US_EAST_1).endpointOverride(URI.create(awsEndpoint()))
                .credentialsProvider(credentials).build();
        USER_REGISTERED_DLQ_URL = createQueue("accounts-user-registered-dlq", Map.of());
        // Faster than the real queue, which waits 30 s and gives up after five attempts.
        USER_REGISTERED_QUEUE_URL = createQueue("accounts-user-registered", Map.of(
                QueueAttributeName.VISIBILITY_TIMEOUT, "1",
                QueueAttributeName.REDRIVE_POLICY, "{\"deadLetterTargetArn\":\"" + arn(USER_REGISTERED_DLQ_URL)
                        + "\",\"maxReceiveCount\":\"2\"}"));
        // A message stays hidden once received, so the tests never see the same one twice.
        TRANSFER_COMPLETED_QUEUE_URL = createQueue("transfer-completed-events",
                Map.of(QueueAttributeName.VISIBILITY_TIMEOUT, "600"));
        try (var sns = SnsClient.builder().region(Region.US_EAST_1).endpointOverride(URI.create(awsEndpoint()))
                .credentialsProvider(credentials).build()) {
            var topicArn = sns.createTopic(request -> request.name("transfer-completed")).topicArn();
            sns.subscribe(request -> request.topicArn(topicArn).protocol("sqs")
                    .endpoint(arn(TRANSFER_COMPLETED_QUEUE_URL)).attributes(Map.of("RawMessageDelivery", "true")));
        }
    }

    @LocalServerPort
    private int port;
    @Autowired
    JdbcClient jdbc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", IntegrationTest::issuer);
        registry.add("mybank.aws.endpoint", IntegrationTest::awsEndpoint);
    }

    int count(String from) {
        return jdbc.sql("SELECT count(*) FROM " + from).query(Integer.class).single();
    }

    ResponseEntity<Map<String, Object>> currentAccount(UUID userId) {
        return get("/accounts/me", token(userId));
    }

    @SuppressWarnings("unchecked")
    ResponseEntity<Map<String, Object>> get(String path, String token) {
        return (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) HTTP.get().uri(url(path))
                .headers(headers -> {
                    if (token != null) {
                        headers.setBearerAuth(token);
                    }
                }).retrieve().toEntity(Map.class);
    }

    String url(String path) {
        return "http://localhost:" + port + path;
    }

    static String token(UUID userId) {
        return token(userId, issuer());
    }

    static String token(UUID userId, String issuer) {
        try {
            var token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.getKeyID()).build(),
                    new JWTClaimsSet.Builder().subject(userId.toString()).issuer(issuer)
                            .expirationTime(Date.from(Instant.now().plusSeconds(60))).build());
            token.sign(new RSASSASigner(KEY));
            return token.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String createQueue(String name, Map<QueueAttributeName, String> attributes) {
        return SQS.createQueue(request -> request.queueName(name).attributes(attributes)).queueUrl();
    }

    private static String arn(String queueUrl) {
        return SQS.getQueueAttributes(request -> request.queueUrl(queueUrl)
                .attributeNames(QueueAttributeName.QUEUE_ARN)).attributes().get(QueueAttributeName.QUEUE_ARN);
    }

    /** Publishes the discovery document and the public key, as Keycloak does. */
    private static HttpServer startIdentityProvider() throws IOException {
        var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        var issuer = issuer(server);
        answer(server, "/realms/mybank/.well-known/openid-configuration",
                "{\"issuer\":\"%s\",\"jwks_uri\":\"%s/certs\"}".formatted(issuer, issuer));
        answer(server, "/realms/mybank/certs", new JWKSet(KEY.toPublicJWK()).toString());
        server.start();
        return server;
    }

    private static void answer(HttpServer server, String path, String body) {
        server.createContext(path, exchange -> {
            var bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private static String issuer() {
        return issuer(IDENTITY_PROVIDER);
    }

    private static String issuer(HttpServer server) {
        return "http://localhost:" + server.getAddress().getPort() + "/realms/mybank";
    }

    private static String awsEndpoint() {
        return "http://localhost:" + FLOCI.getMappedPort(4566);
    }
}

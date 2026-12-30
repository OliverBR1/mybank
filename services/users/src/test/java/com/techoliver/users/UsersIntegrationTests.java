package com.techoliver.users;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Runs the service against a real PostgreSQL and a real Keycloak with the project's own realm. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class UsersIntegrationTests {

    // Keep the versions in sync with infra/compose.yaml.
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.7-alpine");
    private static final GenericContainer<?> KEYCLOAK = new GenericContainer<>("quay.io/keycloak/keycloak:26.8.4")
            .withCommand("start-dev", "--import-realm")
            .withEnv("KC_HEALTH_ENABLED", "true")
            .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
            .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin")
            .withEnv("USERS_SERVICE_CLIENT_SECRET", "test-secret")
            .withCopyFileToContainer(MountableFile.forHostPath("../../infra/keycloak/mybank-realm.json"),
                    "/opt/keycloak/data/import/mybank-realm.json")
            .withExposedPorts(8080, 9000)
            .waitingFor(Wait.forHttp("/health/ready").forPort(9000).withStartupTimeout(Duration.ofMinutes(3)));

    private static final GenericContainer<?> FLOCI = new GenericContainer<>("floci/floci:2.7.0")
            .withExposedPorts(4566).waitingFor(Wait.forListeningPort());

    private static final String PASSWORD = "a-good-password";
    private static final String TEST_CLIENT = "integration-tests";
    private static final JsonMapper JSON = new JsonMapper();
    private static final List<Message> EVENTS = new CopyOnWriteArrayList<>();

    /** Returns error responses instead of throwing. */
    private static final RestClient HTTP = RestClient.builder()
            .defaultStatusHandler(status -> true, (request, response) -> { })
            .build();

    private static SqsClient sqs;
    private static String queueUrl;

    @LocalServerPort
    private int port;
    @Autowired
    private JdbcClient jdbc;

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("mybank.aws.endpoint", UsersIntegrationTests::awsEndpoint);
        registry.add("mybank.keycloak.url", UsersIntegrationTests::keycloakUrl);
        registry.add("spring.security.oauth2.client.registration.keycloak-admin.client-secret", () -> "test-secret");
    }

    @BeforeAll
    static void startContainers() {
        Startables.deepStart(POSTGRES, KEYCLOAK, FLOCI).join();
        createTopicAndQueue();
        // The realm has no client that logs in with a password, so the tests add their own.
        var response = HTTP.post().uri(keycloakUrl() + "/admin/realms/mybank/clients")
                .headers(headers -> headers.setBearerAuth(adminToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("clientId", TEST_CLIENT, "publicClient", true, "directAccessGrantsEnabled", true))
                .retrieve().toBodilessEntity();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void registersAUserWhoCanLogInAfterVerifyingTheEmail() {
        var created = register(user("Maria Silva", "Maria@mybank.test", "529.982.247-25"));

        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody())
                .containsEntry("name", "Maria Silva")
                .containsEntry("email", "maria@mybank.test")
                .containsEntry("document", "52998224725")
                .containsEntry("birthDate", "1990-05-20")
                .containsOnlyKeys("id", "name", "email", "document", "birthDate");

        assertThat(login("maria@mybank.test").getBody()).containsEntry("error_description",
                "Account is not fully set up");

        verifyEmail((String) created.getBody().get("id"));
        var token = (String) login("maria@mybank.test").getBody().get("access_token");
        var me = currentUser(token);

        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(me.getBody()).isEqualTo(created.getBody());
    }

    @Test
    void refusesAnEmailOrDocumentAlreadyRegistered() {
        assertThat(register(user("Ana Souza", "ana@mybank.test", "11144477735")).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        var sameEmail = register(user("Ana Lima", "ana@mybank.test", "12345678909"));
        var sameDocument = register(user("Ana Lima", "ana.lima@mybank.test", "11144477735"));

        assertThat(sameEmail.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(sameDocument.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(sameEmail.getBody().get("detail")).isEqualTo(sameDocument.getBody().get("detail"));
    }

    @Test
    void simultaneousRegistrationsWithTheSameDocumentLeaveASingleLogin(CapturedOutput output) {
        // Own threads: the service runs in this process and its HTTP client needs the common pool, which
        // these blocking calls would use up on a machine with few CPUs.
        try (var threads = Executors.newFixedThreadPool(4)) {
            var requests = Stream.of("race1@mybank.test", "race2@mybank.test", "race3@mybank.test", "race4@mybank.test")
                    .map(email -> CompletableFuture.supplyAsync(
                            () -> register(user("Rui Costa", email, "98765432100")).getStatusCode().value(), threads))
                    .toList();

            assertThat(requests.stream().map(CompletableFuture::join))
                    .containsExactlyInAnyOrder(201, 409, 409, 409);
        }
        assertThat(countLogins("race")).isEqualTo(1);
        assertThat(eventsFor("race")).hasSize(1);
        assertThat(output).doesNotContain("98765432100", PASSWORD);
    }

    /** The profile lives in the users database, so Keycloak's account page must not change its copy. */
    @Test
    void usersCannotChangeTheirNameOrEmailInKeycloak() {
        var created = register(user("Lia Rocha", "lia@mybank.test", "39053344705"));
        verifyEmail((String) created.getBody().get("id"));
        var token = (String) login("lia@mybank.test").getBody().get("access_token");

        var update = HTTP.post().uri(keycloakUrl() + "/realms/mybank/account")
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                .body(Map.of("username", "lia@mybank.test", "email", "changed@mybank.test",
                        "firstName", "Changed", "lastName", "Name"))
                .retrieve().toBodilessEntity();
        var account = HTTP.get().uri(keycloakUrl() + "/realms/mybank/account")
                .headers(headers -> headers.setBearerAuth(token))
                .accept(MediaType.APPLICATION_JSON).retrieve().body(Map.class);

        assertThat(update.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(account).containsEntry("email", "lia@mybank.test").containsEntry("firstName", "Lia");
    }

    @Test
    void publishesTheEventInTheFormatAgreedWithTheOtherServices() throws IOException {
        var created = register(user("Bia Alves", "bia@mybank.test", "15350946056"));

        var message = eventsFor("bia@mybank.test").getFirst();
        var event = JSON.readValue(message.body(), Map.class);
        // The accounts service checks that it can read the same example.
        var example = JSON.readValue(Files.readString(Path.of("../../contracts/user-registered.json")), Map.class);

        assertThat(event.keySet()).isEqualTo(example.keySet());
        assertThat(event).containsEntry("userId", created.getBody().get("id"))
                .containsEntry("name", "Bia Alves").containsEntry("email", "bia@mybank.test");
        assertThat(Instant.parse((String) event.get("occurredAt"))).isBeforeOrEqualTo(Instant.now());
        assertThat(message.body()).doesNotContain("15350946056", PASSWORD);
        assertThat(message.messageAttributes().get("correlationId").stringValue())
                .isEqualTo(created.getHeaders().getFirst("X-Correlation-Id"));
    }

    @Test
    void keepsTheEventUntilSnsIsBack() {
        var docker = FLOCI.getDockerClient();
        docker.pauseContainerCmd(FLOCI.getContainerId()).exec();
        try {
            assertThat(register(user("Leo Dias", "leo@mybank.test", "86288366757")).getStatusCode())
                    .isEqualTo(HttpStatus.CREATED);
            assertThat(pendingEvents("leo@mybank.test")).isEqualTo(1);
        } finally {
            docker.unpauseContainerCmd(FLOCI.getContainerId()).exec();
        }

        assertThat(eventsFor("leo@mybank.test")).isNotEmpty();
        await().atMost(Duration.ofSeconds(20)).until(() -> pendingEvents("leo@mybank.test") == 0);
    }

    @Test
    void savesNothingWhenTheEventCannotBeStored() {
        jdbc.sql("ALTER TABLE outbox RENAME TO outbox_away").update();
        try {
            assertThat(register(user("Gil Nunes", "gil@mybank.test", "71428793860")).getStatusCode())
                    .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        } finally {
            jdbc.sql("ALTER TABLE outbox_away RENAME TO outbox").update();
        }

        assertThat(jdbc.sql("SELECT count(*) FROM users WHERE email = ?").param("gil@mybank.test")
                .query(Integer.class).single()).isZero();
        assertThat(countLogins("gil@mybank.test")).isZero();
    }

    @Test
    void explainsEveryInvalidField() {
        var response = register(Map.of("name", "Maria", "email", "x", "document", "123",
                "birthDate", "2020-01-01", "password", "short"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().get("errors"))
                .asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsOnlyKeys("name", "email", "document", "birthDate", "password");
    }

    @Test
    void refusesAMalformedBody() {
        var body = new HashMap<String, Object>(user("Maria Silva", "other@mybank.test", "12345678909"));
        body.put("birthDate", "20/05/1990");

        assertThat(register(body).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void requiresAValidTokenToReadTheProfile() {
        assertThat(get("/users/me", null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(get("/users/me", "not-a-token").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refusesATokenFromAnotherRealm() {
        assertThat(get("/users/me", adminToken()).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void exposesHealthAndTheCorrelationId() {
        var response = HTTP.get().uri(url("/actuator/health/readiness"))
                .header("X-Correlation-Id", "abc-123").retrieve().toEntity(Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getFirst("X-Correlation-Id")).isEqualTo("abc-123");
    }

    private int pendingEvents(String email) {
        return jdbc.sql("SELECT count(*) FROM outbox WHERE payload LIKE ?").param("%" + email + "%")
                .query(Integer.class).single();
    }

    /** Waits for the first event about this e-mail, then a little longer for repetitions. */
    private static List<Message> eventsFor(String email) {
        await().atMost(Duration.ofSeconds(30)).until(() -> !received(email).isEmpty());
        return received(email);
    }

    private static List<Message> received(String email) {
        EVENTS.addAll(sqs.receiveMessage(request -> request.queueUrl(queueUrl).maxNumberOfMessages(10)
                .waitTimeSeconds(2).messageAttributeNames("All")).messages());
        return EVENTS.stream().filter(message -> message.body().contains("\"" + email)).toList();
    }

    private static void createTopicAndQueue() {
        var credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"));
        var endpoint = URI.create(awsEndpoint());
        // A message stays hidden once received, so the tests never see the same one twice.
        sqs = SqsClient.builder().region(Region.US_EAST_1).endpointOverride(endpoint)
                .credentialsProvider(credentials).build();
        queueUrl = sqs.createQueue(request -> request.queueName("events")
                .attributes(Map.of(QueueAttributeName.VISIBILITY_TIMEOUT, "600"))).queueUrl();
        var queueArn = sqs.getQueueAttributes(request -> request.queueUrl(queueUrl)
                .attributeNames(QueueAttributeName.QUEUE_ARN)).attributes().get(QueueAttributeName.QUEUE_ARN);
        try (var sns = SnsClient.builder().region(Region.US_EAST_1).endpointOverride(endpoint)
                .credentialsProvider(credentials).build()) {
            var topicArn = sns.createTopic(request -> request.name("user-registered")).topicArn();
            sns.subscribe(request -> request.topicArn(topicArn).protocol("sqs").endpoint(queueArn)
                    .attributes(Map.of("RawMessageDelivery", "true")));
        }
    }

    private static String awsEndpoint() {
        return "http://localhost:" + FLOCI.getMappedPort(4566);
    }

    private static Map<String, Object> user(String name, String email, String document) {
        return Map.of("name", name, "email", email, "document", document,
                "birthDate", "1990-05-20", "password", PASSWORD);
    }

    @SuppressWarnings("unchecked")
    private ResponseEntity<Map<String, Object>> register(Map<String, Object> body) {
        return (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) HTTP.post().uri(url("/users"))
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toEntity(Map.class);
    }

    private ResponseEntity<?> currentUser(String token) {
        return get("/users/me", token);
    }

    private ResponseEntity<?> get(String path, String token) {
        return HTTP.get().uri(url(path)).headers(headers -> {
            if (token != null) {
                headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            }
        }).retrieve().toEntity(Map.class);
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private static String keycloakUrl() {
        return "http://localhost:" + KEYCLOAK.getMappedPort(8080);
    }

    private static ResponseEntity<Map<String, Object>> login(String email) {
        return token("mybank", TEST_CLIENT, email, PASSWORD);
    }

    private static String adminToken() {
        return (String) token("master", "admin-cli", "admin", "admin").getBody().get("access_token");
    }

    @SuppressWarnings("unchecked")
    private static ResponseEntity<Map<String, Object>> token(String realm, String client, String user, String password) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "password");
        form.add("client_id", client);
        form.add("username", user);
        form.add("password", password);
        return (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) HTTP.post()
                .uri(keycloakUrl() + "/realms/" + realm + "/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().toEntity(Map.class);
    }

    private static void verifyEmail(String userId) {
        var response = HTTP.put().uri(keycloakUrl() + "/admin/realms/mybank/users/" + userId)
                .headers(headers -> headers.setBearerAuth(adminToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("emailVerified", true)).retrieve().toBodilessEntity();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    private static int countLogins(String search) {
        return HTTP.get().uri(keycloakUrl() + "/admin/realms/mybank/users/count?search=" + search)
                .headers(headers -> headers.setBearerAuth(adminToken()))
                .retrieve().body(Integer.class);
    }
}

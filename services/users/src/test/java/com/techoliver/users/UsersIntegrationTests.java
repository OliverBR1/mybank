package com.techoliver.users;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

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

    private static final String PASSWORD = "a-good-password";
    private static final String TEST_CLIENT = "integration-tests";

    /** Returns error responses instead of throwing. */
    private static final RestClient HTTP = RestClient.builder()
            .defaultStatusHandler(status -> true, (request, response) -> { })
            .build();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("mybank.keycloak.url", UsersIntegrationTests::keycloakUrl);
        registry.add("spring.security.oauth2.client.registration.keycloak-admin.client-secret", () -> "test-secret");
    }

    @BeforeAll
    static void startContainers() {
        Startables.deepStart(POSTGRES, KEYCLOAK).join();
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
        var requests = List.of("race1@mybank.test", "race2@mybank.test", "race3@mybank.test", "race4@mybank.test")
                .stream()
                .map(email -> CompletableFuture.supplyAsync(
                        () -> register(user("Rui Costa", email, "98765432100")).getStatusCode().value()))
                .toList();

        assertThat(requests.stream().map(CompletableFuture::join))
                .containsExactlyInAnyOrder(201, 409, 409, 409);
        assertThat(countLogins("race")).isEqualTo(1);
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

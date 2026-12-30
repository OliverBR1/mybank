package com.techoliver.gateway;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.TestSocketUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.utility.MountableFile;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Logs in through a real Keycloak with the project's own realm. Stubs stand for the services and for the site,
 * and record the calls.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@ExtendWith(OutputCaptureExtension.class)
class GatewayIntegrationTests {

    // Keycloak only accepts the exact redirect address, so the port is chosen before it starts.
    private static final int PORT = TestSocketUtils.findAvailableTcpPort();
    private static final String GATEWAY = "http://localhost:" + PORT;
    private static final String EMAIL = "maria@mybank.test";
    private static final String PASSWORD = "a-good-password";
    private static final String SESSION_COOKIE = "MYBANK_SESSION";
    private static final Pattern LOGIN_FORM = Pattern.compile("<form[^>]*id=\"kc-form-login\"[^>]*action=\"([^\"]+)\"");

    // Keep the version in sync with infra/compose.yaml.
    private static final GenericContainer<?> KEYCLOAK = new GenericContainer<>("quay.io/keycloak/keycloak:26.8.4")
            .withCommand("start-dev", "--import-realm")
            .withEnv("KC_HEALTH_ENABLED", "true")
            .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
            .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin")
            .withEnv("USERS_SERVICE_CLIENT_SECRET", "unused")
            .withEnv("GATEWAY_CLIENT_SECRET", "test-secret")
            .withEnv("GATEWAY_URL", GATEWAY)
            .withCopyFileToContainer(MountableFile.forHostPath("../infra/keycloak/mybank-realm.json"),
                    "/opt/keycloak/data/import/mybank-realm.json")
            .withExposedPorts(8080, 9000)
            .waitingFor(Wait.forHttp("/health/ready").forPort(9000).withStartupTimeout(Duration.ofMinutes(3)));

    // Keep the version in sync with infra/compose.yaml.
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8.12.2-alpine")
            .withCommand("redis-server", "--requirepass", "test-secret", "--maxmemory-policy", "noeviction")
            .withExposedPorts(6379);

    private static final List<ReceivedCall> CALLS = new CopyOnWriteArrayList<>();
    private static final List<ReceivedCall> SITE_CALLS = new CopyOnWriteArrayList<>();
    private static volatile Runnable duringTheCall = () -> { };
    private static HttpServer services;
    private static HttpServer site;

    @Autowired
    private StringRedisTemplate redis;

    private final Browser browser = new Browser();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("server.port", () -> PORT);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", REDIS::getFirstMappedPort);
        registry.add("spring.data.redis.password", () -> "test-secret");
        registry.add("mybank.keycloak.realm-url", () -> keycloakUrl() + "/realms/mybank");
        registry.add("mybank.keycloak.client-secret", () -> "test-secret");
        registry.add("mybank.services.users", () -> "http://localhost:" + services.getAddress().getPort());
        registry.add("mybank.services.accounts", () -> "http://localhost:" + services.getAddress().getPort());
        registry.add("mybank.site-url", () -> "http://localhost:" + site.getAddress().getPort());
    }

    @BeforeAll
    static void start() throws IOException {
        services = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        services.createContext("/", GatewayIntegrationTests::answerAsService);
        services.start();
        site = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        site.createContext("/", GatewayIntegrationTests::answerAsSite);
        site.start();
        Startables.deepStart(KEYCLOAK, REDIS).join();
        admin().post().uri("/users").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", EMAIL, "email", EMAIL, "firstName", "Maria", "lastName", "Silva",
                        "enabled", true, "emailVerified", true,
                        "credentials", List.of(Map.of("type", "password", "value", PASSWORD))))
                .retrieve().toBodilessEntity();
    }

    @AfterAll
    static void stop() {
        services.stop(0);
        site.stop(0);
    }

    @BeforeEach
    void forgetCalls() {
        SITE_CALLS.clear();
        CALLS.clear();
    }

    @Test
    void logsInAndCallsTheServiceWithATokenTheBrowserNeverSees(CapturedOutput output) {
        browser.login();

        var profile = browser.get("/api/users/me");
        assertThat(profile.statusCode()).isEqualTo(200);
        assertThat(profile.body()).contains("Maria Silva");
        assertThat(browser.setCookies(SESSION_COOKIE)).isNotEmpty()
                .allSatisfy(cookie -> assertThat(cookie).contains("HttpOnly").containsIgnoringCase("SameSite=Lax"));

        var call = lastCall();
        assertThat(call.path()).isEqualTo("/users/me");
        assertThat(call.cookie()).isNull();
        var token = call.authorization().substring("Bearer ".length());
        assertThat(token).startsWith("ey");
        assertThat(browser.everythingReceivedFromTheGateway()).doesNotContain(token, "access_token", "refresh_token");
        assertThat(output).doesNotContain(token, PASSWORD);
    }

    @Test
    void publishesTheAccountsServiceOnlyToWhoIsLoggedIn() {
        assertThat(browser.get("/api/accounts/me").statusCode()).isEqualTo(401);
        assertThat(CALLS).isEmpty();

        browser.login();

        assertThat(browser.get("/api/accounts/me").statusCode()).isEqualTo(200);
        assertThat(lastCall().path()).isEqualTo("/accounts/me");
        assertThat(lastCall().authorization()).startsWith("Bearer ey");
    }

    @Test
    void theLoginReplacesTheSessionId() {
        browser.login();

        assertThat(browser.setCookies(SESSION_COOKIE).stream().map(cookie -> cookie.split(";")[0]).distinct())
                .hasSize(2);
    }

    @Test
    void answers401InsteadOfRedirectingWhenNobodyIsLoggedIn() {
        var response = browser.get("/api/users/me");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type")).contains("application/problem+json");
        assertThat(response.body()).contains("Entre na sua conta");
        assertThat(browser.cookie(SESSION_COOKIE)).isNull();
        assertThat(CALLS).isEmpty();
    }

    @Test
    void registersWithoutLoginAndIgnoresATokenSentByTheCaller() {
        browser.get("/api/users/me");

        var response = browser.post("/api/users", "{\"name\":\"Ana\"}", browser.csrfToken(),
                "Authorization", "Bearer forged", "X-Correlation-Id", "abc-123");

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.headers().allValues("Location")).containsExactly("/api/users/me");
        assertThat(response.headers().allValues("X-Correlation-Id")).containsExactly("abc-123");
        var call = lastCall();
        assertThat(call.path()).isEqualTo("/users");
        assertThat(call.body()).isEqualTo("{\"name\":\"Ana\"}");
        assertThat(call.authorization()).isNull();
        assertThat(call.cookie()).isNull();
        assertThat(call.correlationId()).isEqualTo("abc-123");
    }

    @Test
    void refusesAChangeWithoutTheCsrfToken() {
        browser.login();
        CALLS.clear();

        assertThat(browser.post("/api/users", "{}", null).statusCode()).isEqualTo(403);
        assertThat(browser.post("/api/users", "{}", "wrong").statusCode()).isEqualTo(403);
        assertThat(browser.post("/logout", "", null).statusCode()).isEqualTo(403);
        assertThat(CALLS).isEmpty();
        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(200);
    }

    @Test
    void logoutEndsBothSessions() {
        browser.login();
        var oldSession = browser.cookie(SESSION_COOKIE);

        assertThat(browser.post("/logout", "", browser.csrfToken()).statusCode()).isEqualTo(204);

        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(401);
        var reused = new Browser();
        reused.addCookie(SESSION_COOKIE, oldSession);
        assertThat(reused.get("/api/users/me").statusCode()).isEqualTo(401);
        // Keycloak asks for the password again.
        assertThat(browser.openLogin().body()).containsPattern(LOGIN_FORM);
    }

    @Test
    void renewsTheTokenWhileTheKeycloakSessionLasts() {
        // A token this close to the end is renewed on every call.
        setAccessTokenLifespan(30);
        try {
            browser.login();
            assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(200);
            var first = lastCall().authorization();
            assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(200);
            assertThat(lastCall().authorization()).startsWith("Bearer ey").isNotEqualTo(first);

            admin().post().uri("/users/{id}/logout", userId()).retrieve().toBodilessEntity();

            assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(401);
            assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(401);
        } finally {
            setAccessTokenLifespan(300);
        }
    }

    @Test
    void answers503WhenTheServiceFailsToAnswer() {
        browser.login();

        var response = browser.get("/api/users/broken");

        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(response.body()).contains("Serviço indisponível");
    }

    @Test
    void bringsTheSiteWithoutLoginAndWithoutSharingTheSession() {
        var page = browser.get("/extrato");

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).isEqualTo("the site");
        // What the site says about caching wins over the no-store of the API.
        assertThat(page.headers().allValues("Cache-Control")).containsExactly("no-cache");
        assertThat(browser.csrfToken()).isNotBlank();
        assertThat(browser.cookie(SESSION_COOKIE)).isNull();

        browser.login();
        SITE_CALLS.clear();
        browser.get("/inicio");

        assertThat(SITE_CALLS).singleElement().satisfies(call -> {
            assertThat(call.path()).isEqualTo("/inicio");
            assertThat(call.cookie()).isNull();
            assertThat(call.authorization()).isNull();
            assertThat(call.upgrade()).isNull();
        });
    }

    @Test
    void goesBackToThePublicPageWhenTheLoginFails() {
        var response = browser.get("/login/oauth2/code/keycloak?code=unknown&state=unknown");

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location")).hasValueSatisfying(
                location -> assertThat(location).endsWith("/?aviso=login"));
    }

    @Test
    void doesNotPublishOtherPathsOfTheServices() {
        assertThat(browser.get("/api/other").statusCode()).isEqualTo(401);
        assertThat(browser.get("/actuator/env").statusCode()).isEqualTo(401);

        browser.login();
        SITE_CALLS.clear();

        assertThat(browser.get("/api/other").statusCode()).isEqualTo(404);
        assertThat(browser.get("/actuator/env").statusCode()).isEqualTo(404);
        assertThat(SITE_CALLS).isEmpty();
        assertThat(browser.get("/users/me").body()).isEqualTo("the site");
        assertThat(CALLS).isEmpty();
        assertThat(new Browser().get("/actuator/health/readiness").statusCode()).isEqualTo(200);
    }

    @Test
    void theSessionWorksInAnotherGatewayAndOutlivesIt() {
        browser.login();

        try (var another = anotherGateway()) {
            assertThat(browser.get(another, "/api/users/me").statusCode()).isEqualTo(200);
            assertThat(lastCall().authorization()).startsWith("Bearer ey");
        }
        try (var restarted = anotherGateway()) {
            assertThat(browser.get(restarted, "/api/users/me").statusCode()).isEqualTo(200);

            assertThat(browser.post("/logout", "", browser.csrfToken()).statusCode()).isEqualTo(204);
            assertThat(browser.get(restarted, "/api/users/me").statusCode()).isEqualTo(401);
        }
    }

    @Test
    void theSessionExpiresInRedisAfterTheIdleTime() {
        browser.login();
        browser.get("/api/users/me");

        assertThat(redis.getExpire(sessionKey())).isBetween(880L, 900L);
    }

    @Test
    void asksForTheLoginAgainWhenTheSessionCannotBeRead() {
        browser.login();
        redis.opsForHash().put(sessionKey(), "sessionAttr:SPRING_SECURITY_CONTEXT", "from another version");

        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(401);
        assertThat(redis.hasKey(sessionKey())).isFalse();

        // Without the login page, because the Keycloak session goes on.
        assertThat(browser.openLogin().uri()).isEqualTo(URI.create(GATEWAY + "/inicio"));
        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(200);
    }

    @Test
    void answers401WhenTheSessionEndsDuringTheCall() {
        browser.login();
        duringTheCall = () -> redis.delete(sessionKey());
        try {
            var response = browser.get("/api/users/me");

            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.body()).contains("Entre na sua conta").doesNotContain("Maria Silva");
        } finally {
            duringTheCall = () -> { };
        }
        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(401);
    }

    @Test
    void onlyThePublicPagesWorkWhileRedisDoesNotAnswer() {
        browser.login();
        var docker = REDIS.getDockerClient();
        docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            var start = System.nanoTime();
            var response = browser.get("/api/users/me");
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
            assertThat(response.statusCode()).isEqualTo(503);
            assertThat(response.headers().firstValue("Content-Type")).contains("application/problem+json");
            assertThat(response.headers().firstValue("X-Correlation-Id")).isPresent();
            assertThat(response.body()).contains("Serviço indisponível");

            assertThat(browser.get("/extrato").body()).isEqualTo("the site");
            assertLoginFails(browser);
            assertLoginFails(new Browser());
            assertThat(browser.get("/actuator/health/readiness").statusCode()).isEqualTo(200);
            assertThat(browser.get("/actuator/health").statusCode()).isEqualTo(503);
        } finally {
            docker.unpauseContainerCmd(REDIS.getContainerId()).exec();
        }

        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(200);
    }

    @Test
    void keepsTheSessionsWhenTheMemoryOfRedisIsFull() {
        browser.login();
        setRedisMemory("1");
        try {
            assertLoginFails(new Browser());
        } finally {
            setRedisMemory("0");
        }

        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(200);
    }

    private record ReceivedCall(String path, String authorization, String cookie, String correlationId, String upgrade,
                                String body) {
    }

    private static ConfigurableApplicationContext anotherGateway() {
        return new SpringApplicationBuilder(GatewayApplication.class).run(
                "--server.port=0",
                "--spring.data.redis.host=" + REDIS.getHost(),
                "--spring.data.redis.port=" + REDIS.getFirstMappedPort(),
                "--spring.data.redis.password=test-secret",
                "--mybank.keycloak.realm-url=" + keycloakUrl() + "/realms/mybank",
                "--mybank.keycloak.client-secret=test-secret",
                "--mybank.services.users=http://localhost:" + services.getAddress().getPort());
    }

    private String sessionKey() {
        var id = new String(Base64.getDecoder().decode(browser.cookie(SESSION_COOKIE)), StandardCharsets.UTF_8);
        return "spring:session:sessions:" + id;
    }

    private void setRedisMemory(String bytes) {
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().setConfig("maxmemory", bytes);
            return null;
        });
    }

    private static void assertLoginFails(Browser browser) {
        var response = browser.get("/oauth2/authorization/keycloak");
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location")).hasValueSatisfying(
                location -> assertThat(location).endsWith("/?aviso=login"));
    }

    private static ReceivedCall lastCall() {
        return CALLS.getLast();
    }

    private static ReceivedCall received(HttpExchange exchange) throws IOException {
        var headers = exchange.getRequestHeaders();
        return new ReceivedCall(exchange.getRequestURI().getPath(), headers.getFirst("Authorization"),
                headers.getFirst("Cookie"), headers.getFirst("X-Correlation-Id"), headers.getFirst("Upgrade"),
                new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    }

    private static void answerAsSite(HttpExchange exchange) throws IOException {
        SITE_CALLS.add(received(exchange));
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        var body = "the site".getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private static void answerAsService(HttpExchange exchange) throws IOException {
        var headers = exchange.getRequestHeaders();
        var path = exchange.getRequestURI().getPath();
        CALLS.add(received(exchange));
        duringTheCall.run();
        if (path.equals("/users/broken")) {
            exchange.close();
            return;
        }
        var registering = exchange.getRequestMethod().equals("POST");
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.getResponseHeaders().set("X-Correlation-Id", headers.getFirst("X-Correlation-Id"));
        if (registering) {
            exchange.getResponseHeaders().set("Location", "/users/me");
        }
        var body = "{\"name\":\"Maria Silva\"}".getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(registering ? 201 : 200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private static String keycloakUrl() {
        return "http://localhost:" + KEYCLOAK.getMappedPort(8080);
    }

    private static RestClient admin() {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "password");
        form.add("client_id", "admin-cli");
        form.add("username", "admin");
        form.add("password", "admin");
        var token = (String) RestClient.create().post()
                .uri(keycloakUrl() + "/realms/master/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                .retrieve().body(Map.class).get("access_token");
        return RestClient.builder().baseUrl(keycloakUrl() + "/admin/realms/mybank")
                .defaultHeaders(headers -> headers.setBearerAuth(token)).build();
    }

    private static String userId() {
        return (String) admin().get().uri("/users?username={email}", EMAIL)
                .retrieve().body(Map[].class)[0].get("id");
    }

    private static void setAccessTokenLifespan(int seconds) {
        admin().put().uri("").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("accessTokenLifespan", seconds)).retrieve().toBodilessEntity();
    }

    /** Keeps cookies and follows redirects like a browser, remembering what the gateway sent. */
    private static final class Browser {

        private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();
        private final List<HttpResponse<String>> fromGateway = new CopyOnWriteArrayList<>();

        HttpResponse<String> openLogin() {
            return follow(get("/oauth2/authorization/keycloak"));
        }

        HttpResponse<String> login() {
            var page = openLogin();
            var action = LOGIN_FORM.matcher(page.body());
            assertThat(action.find()).as("login form in %s", page.body()).isTrue();
            var form = "username=" + encode(EMAIL) + "&password=" + encode(PASSWORD);
            var landing = follow(send(HttpRequest.newBuilder(URI.create(action.group(1).replace("&amp;", "&")))
                    .header("Content-Type", MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofString(form))));
            assertThat(landing.uri()).as("page after the login").isEqualTo(URI.create(GATEWAY + "/inicio"));
            return landing;
        }

        HttpResponse<String> get(String path) {
            return send(HttpRequest.newBuilder(URI.create(GATEWAY + path)));
        }

        HttpResponse<String> get(ConfigurableApplicationContext gateway, String path) {
            var port = gateway.getEnvironment().getProperty("local.server.port");
            return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)));
        }

        HttpResponse<String> post(String path, String body, String csrfToken, String... headers) {
            var request = HttpRequest.newBuilder(URI.create(GATEWAY + path))
                    .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            if (csrfToken != null) {
                request.header("X-XSRF-TOKEN", csrfToken);
            }
            if (headers.length > 0) {
                request.headers(headers);
            }
            return send(request);
        }

        String csrfToken() {
            return cookie("XSRF-TOKEN");
        }

        String cookie(String name) {
            return cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> cookie.getName().equals(name))
                    .map(HttpCookie::getValue).findFirst().orElse(null);
        }

        void addCookie(String name, String value) {
            var cookie = new HttpCookie(name, value);
            cookie.setPath("/");
            cookie.setVersion(0);
            cookies.getCookieStore().add(URI.create(GATEWAY), cookie);
        }

        List<String> setCookies(String name) {
            return fromGateway.stream().flatMap(response -> response.headers().allValues("Set-Cookie").stream())
                    .filter(cookie -> cookie.startsWith(name + "=")).toList();
        }

        String everythingReceivedFromTheGateway() {
            var text = new StringBuilder();
            fromGateway.forEach(response -> text.append(response.headers().map()).append(response.body()));
            return text.toString();
        }

        private HttpResponse<String> follow(HttpResponse<String> response) {
            var current = response;
            for (var hops = 0; current.statusCode() / 100 == 3 && hops < 10; hops++) {
                var location = current.headers().firstValue("Location").orElseThrow();
                current = send(HttpRequest.newBuilder(current.uri().resolve(location)));
            }
            return current;
        }

        private HttpResponse<String> send(HttpRequest.Builder request) {
            try {
                var response = http.send(request.timeout(Duration.ofSeconds(20)).build(),
                        HttpResponse.BodyHandlers.ofString());
                // Browsers treat localhost as secure, but this client does not.
                cookies.getCookieStore().getCookies().forEach(cookie -> {
                    cookie.setSecure(false);
                    cookie.setVersion(0);
                });
                if (response.uri().getPort() == PORT) {
                    fromGateway.add(response);
                }
                return response;
            } catch (IOException e) {
                throw new IllegalStateException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }

        private static String encode(String value) {
            return URLEncoder.encode(value, StandardCharsets.UTF_8);
        }
    }
}

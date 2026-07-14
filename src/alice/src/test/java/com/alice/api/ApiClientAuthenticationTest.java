package com.alice.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("unit")
class ApiClientAuthenticationTest {

    private final BlockingQueue<CapturedRequest> requests = new LinkedBlockingQueue<>();
    private volatile int responseStatus;
    private volatile String responseBody;
    private HttpServer server;
    private ApiClient client;

    @BeforeEach
    void setUp() throws IOException {
        BearerTokenStore.clear();
        responseStatus = 200;
        responseBody = "{}";
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        client = new ApiClient("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void tearDown() {
        BearerTokenStore.clear();
        server.stop(0);
    }

    @Test
    void loginAndRegister_omitBearerAndParseTokenWithExpiry() throws Exception {
        BearerTokenStore.store("stale-token", futureExpiry());
        responseBody = """
            {"user":{"publicKey":"pk","username":"alice","friendlyName":"Alice","role":"SENDER"},
             "accessToken":"login-token","expiresAt":4102444800}
            """;

        ApiClient.LoginResult login = client.login("alice", "password");
        CapturedRequest loginRequest = takeRequest();

        assertNull(loginRequest.authorization());
        assertEquals("/api/auth/login", loginRequest.path());
        assertEquals("login-token", login.accessToken());
        assertEquals(4_102_444_800L, login.expiresAt());

        responseBody = """
            {"user":{"publicKey":"pk2","username":"bob","friendlyName":"Bob","role":"COURIER"},
             "privateKey":"private-key","accessToken":"register-token","expiresAt":4102444801}
            """;

        ApiClient.RegisterResult registration =
            client.register("bob", "password", "Bob", "COURIER");
        CapturedRequest registerRequest = takeRequest();

        assertNull(registerRequest.authorization());
        assertEquals("/api/auth/register", registerRequest.path());
        assertEquals("register-token", registration.accessToken());
        assertEquals(4_102_444_801L, registration.expiresAt());
    }

    @Test
    void protectedGet_sendsExactBearerAndNeverCallerPkInUri() throws Exception {
        BearerTokenStore.store("access-token", futureExpiry());
        responseBody = """
            {"assetId":"asset-1","currentStatus":"CREATED","damaged":false,
             "genesisTimestamp":1,"lastUpdated":2}
            """;

        client.getAssetStatus("asset-1");
        CapturedRequest request = takeRequest();

        assertEquals("GET", request.method());
        assertEquals("Bearer access-token", request.authorization());
        assertEquals("/api/shipments/asset-1/status", request.path());
        assertNull(request.query());
    }

    @Test
    void protectedPostAndPatch_sendExactBearerWithoutIdentityQuery() throws Exception {
        BearerTokenStore.store("access-token", futureExpiry());
        responseBody = """
            {"result":"INTACT","blocksChecked":1,"performedAt":1}
            """;

        client.runIntegrityCheck();
        CapturedRequest post = takeRequest();
        assertEquals("POST", post.method());
        assertEquals("Bearer access-token", post.authorization());
        assertEquals("/api/integrity/check", post.path());
        assertNull(post.query());

        responseBody = "";
        client.updateUserRole("target-public-key", "COURIER");
        CapturedRequest patch = takeRequest();
        assertEquals("PATCH", patch.method());
        assertEquals("Bearer access-token", patch.authorization());
        assertEquals("/api/admin/users/role", patch.path());
        assertNull(patch.query());
    }

    @Test
    void protectedRequest_withoutTokenFailsBeforeNetwork() throws Exception {
        SessionExpiredException error = assertThrows(
            SessionExpiredException.class, client::listUsers);

        assertEquals(401, error.getStatusCode());
        assertEquals("No authenticated API session.", error.getResponseBody());
        assertNull(requests.poll(150, TimeUnit.MILLISECONDS));
    }

    @Test
    void protectedRequest_server401ClearsTokenAndPreservesBody() throws Exception {
        BearerTokenStore.store("rejected-token", futureExpiry());
        responseStatus = 401;
        responseBody = "Token expired on server";
        AtomicInteger expiryNotifications = new AtomicInteger();
        Runnable listener = expiryNotifications::incrementAndGet;
        BearerTokenStore.addSessionExpiredListener(listener);

        SessionExpiredException error;
        try {
            error = assertThrows(SessionExpiredException.class, client::listUsers);
        } finally {
            BearerTokenStore.removeSessionExpiredListener(listener);
        }

        assertEquals(401, error.getStatusCode());
        assertEquals("Token expired on server", error.getResponseBody());
        assertFalse(BearerTokenStore.hasToken());
        assertEquals(1, expiryNotifications.get());
        assertEquals("Bearer rejected-token", takeRequest().authorization());
    }

    @Test
    void protectedRequest_locallyExpiredTokenClearsBeforeNetwork() throws Exception {
        BearerTokenStore.store("expired-token", Instant.now().getEpochSecond() - 1);

        SessionExpiredException error = assertThrows(
            SessionExpiredException.class, client::listUsers);

        assertEquals("The API session has expired.", error.getResponseBody());
        assertFalse(BearerTokenStore.hasToken());
        assertNull(requests.poll(150, TimeUnit.MILLISECONDS));
    }

    @Test
    void logoutAsync_isProtectedAndBestEffort() throws Exception {
        BearerTokenStore.store("logout-token", futureExpiry());

        client.logoutAsync().get(2, TimeUnit.SECONDS);
        CapturedRequest request = takeRequest();

        assertEquals("POST", request.method());
        assertEquals("/api/auth/logout", request.path());
        assertEquals("Bearer logout-token", request.authorization());
        assertNull(request.query());
    }

    private long futureExpiry() {
        return Instant.now().plusSeconds(3600).getEpochSecond();
    }

    private CapturedRequest takeRequest() throws InterruptedException {
        CapturedRequest request = requests.poll(2, TimeUnit.SECONDS);
        if (request == null) {
            throw new AssertionError("The local API server did not receive a request");
        }
        return request;
    }

    private void handle(HttpExchange exchange) throws IOException {
        exchange.getRequestBody().readAllBytes();
        requests.add(new CapturedRequest(
            exchange.getRequestMethod(),
            exchange.getRequestURI().getPath(),
            exchange.getRequestURI().getRawQuery(),
            exchange.getRequestHeaders().getFirst("Authorization")));
        byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(responseStatus, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private record CapturedRequest(
        String method,
        String path,
        String query,
        String authorization
    ) {}
}

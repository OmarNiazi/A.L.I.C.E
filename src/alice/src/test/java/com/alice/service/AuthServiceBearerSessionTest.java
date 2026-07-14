package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.api.BearerTokenStore;
import com.alice.api.SessionExpiredException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("unit")
class AuthServiceBearerSessionTest {

    @TempDir
    Path tempDir;

    private FakeApiClient apiClient;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        AuthService.logout();
        apiClient = new FakeApiClient();
        authService = new AuthService(
            apiClient, new KeyStoreService(tempDir.resolve("keystore.dat")));
    }

    @AfterEach
    void tearDown() {
        AuthService.logout();
    }

    @Test
    void login_successStoresBearerExpiryInProcessMemory() throws Exception {
        apiClient.loginResult = loginResult("first-token", 4_102_444_800L);

        authService.login("alice", "password");

        assertTrue(BearerTokenStore.hasToken());
        assertEquals(4_102_444_800L, BearerTokenStore.expiresAtEpochSeconds());
        assertEquals("alice", AuthService.getCurrentUser().getUsername());
    }

    @Test
    void failedLoginClearsPreviousLocalSessionBeforeAuthentication() throws Exception {
        apiClient.loginResult = loginResult("first-token", 4_102_444_800L);
        authService.login("alice", "password");
        apiClient.loginResult = null;

        assertNull(authService.login("alice", "wrong-password"));

        assertFalse(BearerTokenStore.hasToken());
        assertNull(AuthService.getCurrentUser());
    }

    @Test
    void secondLoginReplacesExpiryAndRevokesOldSessionBestEffort() throws Exception {
        apiClient.loginResult = loginResult("first-token", 4_102_444_800L);
        authService.login("alice", "password");
        apiClient.loginResult = loginResult("second-token", 4_102_444_900L);

        authService.login("alice", "password");

        assertEquals(1, apiClient.logoutCalls);
        assertTrue(apiClient.tokenPresentDuringLogout);
        assertEquals(4_102_444_900L, BearerTokenStore.expiresAtEpochSeconds());
    }

    @Test
    void logoutStartsProtectedRemoteLogoutThenAlwaysClearsLocalState() throws Exception {
        apiClient.loginResult = loginResult("logout-token", 4_102_444_800L);
        authService.login("alice", "password");

        AuthService.logout();

        assertEquals(1, apiClient.logoutCalls);
        assertTrue(apiClient.tokenPresentDuringLogout);
        assertFalse(BearerTokenStore.hasToken());
        assertNull(AuthService.getCurrentUser());
    }

    @Test
    void expireSessionClearsLocalStateWithoutAnotherRemoteRequest() throws Exception {
        apiClient.loginResult = loginResult("expired-token", 4_102_444_800L);
        authService.login("alice", "password");

        AuthService.expireSession();

        assertEquals(0, apiClient.logoutCalls);
        assertFalse(BearerTokenStore.hasToken());
        assertNull(AuthService.getCurrentUser());
    }

    @Test
    void expiredProtectedRequestNotifiesAuthServiceAndClearsWholeSession() throws Exception {
        apiClient.loginResult = loginResult("expired-token", 1L);
        authService.login("alice", "password");

        assertThrows(SessionExpiredException.class, apiClient::listUsers);

        assertFalse(BearerTokenStore.hasToken());
        assertNull(AuthService.getCurrentUser());
        assertNull(AuthService.getCurrentPrivateKey());
    }

    private ApiClient.LoginResult loginResult(String token, long expiresAt) {
        return new ApiClient.LoginResult(
            "public-key", "alice", "Alice", "SENDER", token, expiresAt);
    }

    private static final class FakeApiClient extends ApiClient {
        private LoginResult loginResult;
        private int logoutCalls;
        private boolean tokenPresentDuringLogout;

        private FakeApiClient() {
            super("http://localhost");
        }

        @Override
        public LoginResult login(String username, String password) {
            return loginResult;
        }

        @Override
        public CompletableFuture<Void> logoutAsync() {
            logoutCalls++;
            tokenPresentDuringLogout = BearerTokenStore.hasToken();
            return CompletableFuture.completedFuture(null);
        }
    }
}

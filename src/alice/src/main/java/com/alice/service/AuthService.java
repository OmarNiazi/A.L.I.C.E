package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.api.BearerTokenStore;
import com.alice.blockchain.CryptoUtil;
import com.alice.model.User;

import java.io.IOException;

/**
 * Handles login, registration, and session state for the desktop client.
 *
 * All DB access is delegated to the alice-api REST API via {@link ApiClient}.
 * User and private-key session state is held here as static fields because this
 * is a single-user desktop application. The API bearer token is kept separately
 * in the process-memory-only {@link BearerTokenStore}.
 */
public class AuthService {

    private static volatile User currentUser;
    private static volatile String currentPrivateKeyHex;
    private static volatile ApiClient sessionApiClient;

    static {
        BearerTokenStore.addSessionExpiredListener(AuthService::expireSession);
    }

    private final ApiClient apiClient;
    private final KeyStoreService keyStore;
    private String lastRegistrationWarning;

    public AuthService() {
        this(new ApiClient(), new KeyStoreService());
    }

    AuthService(ApiClient apiClient, KeyStoreService keyStore) {
        this.apiClient = apiClient;
        this.keyStore = keyStore;
    }

    /**
     * Authenticates a user against the API.
     * Also attempts to auto-load the stored private key if available.
     *
     * @return the logged-in {@link User}, or {@code null} if credentials are wrong
     * @throws IOException on network error or unexpected API response
     */
    public User login(String username, String password) throws IOException {
        // Re-authentication must never reuse a previous account's bearer token.
        logout();
        ApiClient.LoginResult result = apiClient.login(username, password);
        if (result == null) return null;  // 401 - bad credentials
        User authenticatedUser = new User(
            result.publicKey(),
            result.username(),
            result.friendlyName(),
            User.Role.valueOf(result.role())
        );
        BearerTokenStore.store(result.accessToken(), result.expiresAt());
        currentUser = authenticatedUser;
        sessionApiClient = apiClient;

        // Attempt to auto-load only this account's stored private key. The
        // service also performs a validated, best-effort legacy migration.
        if (keyStore.hasStoredKey(currentUser.getPublicKey())) {
            try {
                String storedKey = keyStore.loadKey(currentUser.getPublicKey(), password);
                if (privateKeyMatchesCurrentUser(storedKey)) {
                    currentPrivateKeyHex = storedKey;
                }
            } catch (IOException e) {
                // Key exists but password doesn't match - ignore, user will need to load manually
            }
        }

        return currentUser;
    }

    /**
     * Registers a new user via the API. Key-pair generation and adaptive password
     * hashing happen server-side; the private key is returned once and stored here.
     *
     * Sets {@code currentUser} and {@code currentPrivateKeyHex} on success
     * (auto-login - no separate login call required after registration).
     * Also securely stores the private key encrypted with the user's password.
     *
     * @throws IllegalArgumentException if the username is already taken (API 400)
     * @throws IOException on network error or unexpected API response
     */
    public User register(String username, String password,
                         String friendlyName, String role) throws IOException {
        lastRegistrationWarning = null;
        // Registration establishes a new authenticated account and therefore
        // replaces any existing API session.
        logout();
        // IllegalArgumentException (username taken) propagates to the caller unchanged.
        ApiClient.RegisterResult result = apiClient.register(username, password, friendlyName, role);
        User registeredUser = new User(
            result.publicKey(),
            result.username(),
            result.friendlyName(),
            User.Role.valueOf(result.role())
        );
        BearerTokenStore.store(result.accessToken(), result.expiresAt());
        currentPrivateKeyHex = result.privateKey();
        currentUser = registeredUser;
        sessionApiClient = apiClient;

        // Remote registration has already succeeded at this point. A local storage
        // failure must not discard the API's one-time private-key response.
        try {
            keyStore.storeKey(currentUser.getPublicKey(), currentPrivateKeyHex, password);
        } catch (IOException error) {
            lastRegistrationWarning = "The account was created, but the encrypted local "
                + "private-key copy could not be saved. Save the manual backup before leaving.";
        }

        return currentUser;
    }

    public String getLastRegistrationWarning() {
        return lastRegistrationWarning;
    }

    /**
     * Manually loads and caches the private key for the current session.
     * Used when auto-load fails (wrong password) or key wasn't stored.
     *
     * @param privateKeyHex the private key to cache
     */
    public static void setSessionPrivateKey(String privateKeyHex) {
        currentPrivateKeyHex = privateKeyHex;
    }

    public static boolean privateKeyMatchesCurrentUser(String privateKeyHex) {
        if (currentUser == null || privateKeyHex == null || privateKeyHex.isBlank()) {
            return false;
        }
        return CryptoUtil.keysMatch(privateKeyHex, currentUser.getPublicKey());
    }

    /**
     * Stores the current session private key to disk encrypted with password.
     */
    public void savePrivateKeyToStore(String privateKeyHex, String password) throws IOException {
        if (currentUser == null) {
            throw new IllegalStateException("A user must be logged in before saving a private key");
        }
        if (!privateKeyMatchesCurrentUser(privateKeyHex)) {
            throw new IllegalArgumentException("Private key does not match the logged-in account");
        }
        keyStore.storeKey(currentUser.getPublicKey(), privateKeyHex.trim(), password);
        currentPrivateKeyHex = privateKeyHex.trim();
    }

    public static User   getCurrentUser()        { return currentUser; }
    public static String getCurrentPrivateKey()  { return currentPrivateKeyHex; }
    public static void logout() {
        ApiClient client = sessionApiClient;
        try {
            if (client != null && BearerTokenStore.hasToken()) {
                // The request captures the token synchronously; local teardown
                // does not wait for the remote best-effort revocation response.
                client.logoutAsync();
            }
        } catch (RuntimeException ignored) {
            // Remote logout is best effort. Local credentials must always clear.
        } finally {
            expireSession();
        }
    }

    /** Clears local state after an API-authentication expiry without another API call. */
    public static void expireSession() {
        currentUser = null;
        currentPrivateKeyHex = null;
        sessionApiClient = null;
        BearerTokenStore.clear();
    }
}

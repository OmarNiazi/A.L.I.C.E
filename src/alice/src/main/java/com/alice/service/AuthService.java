package com.alice.service;

import com.alice.api.ApiClient;
import com.alice.model.User;

import java.io.IOException;

/**
 * Handles login, registration, and session state for the desktop client.
 *
 * All DB access is delegated to the alice-api REST API via {@link ApiClient}.
 * Session state (currentUser, currentPrivateKeyHex) is held here as static fields
 * because this is a single-user desktop application.
 */
public class AuthService {

    private static User   currentUser;
    private static String currentPrivateKeyHex;

    private final ApiClient apiClient = new ApiClient();
    private final KeyStoreService keyStore = new KeyStoreService();

    /**
     * Authenticates a user against the API.
     * Also attempts to auto-load the stored private key if available.
     *
     * @return the logged-in {@link User}, or {@code null} if credentials are wrong
     * @throws IOException on network error or unexpected API response
     */
    public User login(String username, String password) throws IOException {
        ApiClient.LoginResult result = apiClient.login(username, password);
        if (result == null) return null;  // 401 - bad credentials
        currentUser = new User(
            result.publicKey(),
            result.username(),
            result.friendlyName(),
            User.Role.valueOf(result.role())
        );

        // Attempt to auto-load stored private key
        if (keyStore.hasStoredKey()) {
            try {
                String storedKey = keyStore.loadKey(password);
                if (storedKey != null) {
                    currentPrivateKeyHex = storedKey;
                }
            } catch (IOException e) {
                // Key exists but password doesn't match - ignore, user will need to load manually
            }
        }

        return currentUser;
    }

    /**
     * Registers a new user via the API. Key-pair generation and password hashing
     * happen server-side; the private key is returned once and stored here.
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
        // IllegalArgumentException (username taken) propagates to the caller unchanged.
        ApiClient.RegisterResult result = apiClient.register(username, password, friendlyName, role);
        currentPrivateKeyHex = result.privateKey();
        currentUser = new User(
            result.publicKey(),
            result.username(),
            result.friendlyName(),
            User.Role.valueOf(result.role())
        );

        // Store private key securely for future sessions
        keyStore.storeKey(currentPrivateKeyHex, password);

        return currentUser;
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

    /**
     * Stores the current session private key to disk encrypted with password.
     */
    public void savePrivateKeyToStore(String privateKeyHex, String password) throws IOException {
        keyStore.storeKey(privateKeyHex, password);
        currentPrivateKeyHex = privateKeyHex;
    }

    public static User   getCurrentUser()        { return currentUser; }
    public static String getCurrentPrivateKey()  { return currentPrivateKeyHex; }
    public static void   logout()                { currentUser = null; currentPrivateKeyHex = null; }
}

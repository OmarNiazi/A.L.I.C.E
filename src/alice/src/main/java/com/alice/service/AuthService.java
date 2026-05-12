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

    /**
     * Authenticates a user against the API.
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
        return currentUser;
    }

    /**
     * Registers a new user via the API. Key-pair generation and password hashing
     * happen server-side; the private key is returned once and stored here.
     *
     * Sets {@code currentUser} and {@code currentPrivateKeyHex} on success
     * (auto-login - no separate login call required after registration).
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
        return currentUser;
    }

    public static User   getCurrentUser()        { return currentUser; }
    public static String getCurrentPrivateKey()  { return currentPrivateKeyHex; }
    public static void   logout()                { currentUser = null; currentPrivateKeyHex = null; }
}















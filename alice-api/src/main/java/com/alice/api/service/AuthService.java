package com.alice.api.service;

import com.alice.api.db.UserDAO;
import com.alice.api.dto.RegisterResponse;
import com.alice.api.dto.UserResponse;
import com.alice.api.model.User;
import com.alice.api.util.CryptoUtil;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Set;

@Service
public class AuthService {

    private static final Set<String> SELF_REGISTRATION_ROLES =
        Set.of("SENDER", "COURIER", "RECEIVER");

    private final UserDAO userDAO;

    public AuthService(UserDAO userDAO) {
        this.userDAO = userDAO;
    }

    public UserResponse login(String username, String password) throws SQLException {
        String hash = CryptoUtil.sha256(password);
        User user = userDAO.login(username, hash);
        if (user == null) return null;
        return toResponse(user);
    }

    public RegisterResponse register(String username, String password,
                                     String friendlyName, String role) throws SQLException {
        String normalizedRole = validateRegistrationInput(
            username, password, friendlyName, role);
        if (userDAO.usernameExists(username)) {
            throw new IllegalArgumentException("Username already taken.");
        }

        KeyPair keyPair       = CryptoUtil.generateKeyPair();
        String publicKeyHex   = CryptoUtil.publicKeyToHex(keyPair.getPublic());
        String privateKeyHex  = CryptoUtil.privateKeyToHex(keyPair.getPrivate());
        String passwordHash   = CryptoUtil.sha256(password);

        userDAO.register(publicKeyHex, username, passwordHash, friendlyName, normalizedRole);

        return new RegisterResponse(
            new UserResponse(publicKeyHex, username, friendlyName, normalizedRole),
            privateKeyHex
        );
    }

    static String validateRegistrationInput(String username, String password,
                                            String friendlyName, String role) {
        if (username == null || username.isBlank()
                || password == null || password.isBlank()
                || friendlyName == null || friendlyName.isBlank()) {
            throw new IllegalArgumentException(
                "Username, password, and friendly name are required.");
        }
        if (password.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters.");
        }
        if (username.length() > 50) {
            throw new IllegalArgumentException("Username must not exceed 50 characters.");
        }
        if (friendlyName.length() > 100) {
            throw new IllegalArgumentException("Friendly name must not exceed 100 characters.");
        }
        if (password.length() > 1024) {
            throw new IllegalArgumentException("Password must not exceed 1024 characters.");
        }
        if (role == null || role.isBlank()) {
            throw new IllegalArgumentException("A registration role is required.");
        }
        String normalizedRole = role.trim().toUpperCase(Locale.ROOT);
        if (!SELF_REGISTRATION_ROLES.contains(normalizedRole)) {
            throw new IllegalArgumentException(
                "Role must be SENDER, COURIER, or RECEIVER.");
        }
        return normalizedRole;
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
            user.getPublicKey(),
            user.getUsername(),
            user.getFriendlyName(),
            user.getRole().name(),
            user.getAccountStatus().name()
        );
    }
}

package com.alice.api.service;

import com.alice.api.db.UserDAO;
import com.alice.api.dto.RegisterResponse;
import com.alice.api.dto.UserResponse;
import com.alice.api.model.User;
import com.alice.api.util.CryptoUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class AuthService {

    private static final Set<String> SELF_REGISTRATION_ROLES =
        Set.of("SENDER", "COURIER", "RECEIVER");
    private static final Pattern LEGACY_SHA256 = Pattern.compile("[0-9a-fA-F]{64}");
    private static final String BCRYPT_SHA256_PREFIX = "{bcrypt-sha256}";
    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

    private final UserDAO userDAO;
    private final BCryptPasswordEncoder passwordEncoder;
    private final SessionService sessionService;

    public AuthService(UserDAO userDAO) {
        this(userDAO, new BCryptPasswordEncoder(), null);
    }

    @Autowired
    public AuthService(UserDAO userDAO, SessionService sessionService) {
        this(userDAO, new BCryptPasswordEncoder(), sessionService);
    }

    AuthService(UserDAO userDAO, BCryptPasswordEncoder passwordEncoder) {
        this(userDAO, passwordEncoder, null);
    }

    private AuthService(UserDAO userDAO, BCryptPasswordEncoder passwordEncoder,
                        SessionService sessionService) {
        this.userDAO = userDAO;
        this.passwordEncoder = passwordEncoder;
        this.sessionService = sessionService;
    }

    public UserResponse login(String username, String password) throws SQLException {
        if (username == null || username.isBlank() || password == null) return null;
        UserDAO.LoginRecord login = userDAO.findForLogin(username);
        if (login == null || !passwordMatches(password, login.passwordHash())) return null;

        if (isLegacySha256(login.passwordHash())) {
            userDAO.upgradePasswordHash(
                login.user().getPublicKey(),
                login.passwordHash(),
                encodeLegacyUpgrade(password)
            );
        }
        return toResponse(login.user());
    }

    /**
     * Commits account creation and its first bearer session together. A session
     * insert failure rolls back the user row, preventing that partial-write
     * path from consuming the one-time private key.
     */
    @Transactional(rollbackFor = Exception.class)
    public RegisterResponse registerAndIssueSession(
            String username, String password, String friendlyName, String role,
            String ipAddress) throws SQLException {
        RegisterResponse response = register(username, password, friendlyName, role);
        SessionService.IssuedSession session =
            sessionService.issue(response.getUser(), ipAddress);
        response.setAccessToken(session.accessToken());
        response.setExpiresAt(session.expiresAt());
        return response;
    }

    RegisterResponse register(String username, String password,
                              String friendlyName, String role) throws SQLException {
        String normalizedRole = validateRegistrationInput(
            username, password, friendlyName, role);
        if (userDAO.usernameExists(username)) {
            throw new IllegalArgumentException("Username already taken.");
        }

        KeyPair keyPair       = CryptoUtil.generateKeyPair();
        String publicKeyHex   = CryptoUtil.publicKeyToHex(keyPair.getPublic());
        String privateKeyHex  = CryptoUtil.privateKeyToHex(keyPair.getPrivate());
        String passwordHash   = passwordEncoder.encode(password);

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
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("Password must not exceed 72 UTF-8 bytes.");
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

    private boolean passwordMatches(String password, String storedHash) {
        if (storedHash == null || storedHash.isBlank()) return false;
        if (isLegacySha256(storedHash)) {
            byte[] expected = storedHash.toLowerCase(Locale.ROOT)
                .getBytes(StandardCharsets.US_ASCII);
            byte[] actual = CryptoUtil.sha256(password)
                .getBytes(StandardCharsets.US_ASCII);
            return MessageDigest.isEqual(expected, actual);
        }
        if (storedHash.startsWith(BCRYPT_SHA256_PREFIX)) {
            try {
                return passwordEncoder.matches(
                    CryptoUtil.sha256(password),
                    storedHash.substring(BCRYPT_SHA256_PREFIX.length()));
            } catch (IllegalArgumentException error) {
                return false;
            }
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            return false;
        }
        try {
            return passwordEncoder.matches(password, storedHash);
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private boolean isLegacySha256(String storedHash) {
        return storedHash != null && LEGACY_SHA256.matcher(storedHash).matches();
    }

    /**
     * Historical registration allowed passwords longer than BCrypt's 72-byte
     * input ceiling. Preserve those accounts by BCrypt-wrapping their SHA-256
     * digest with an explicit marker; ordinary passwords remain standard BCrypt.
     */
    private String encodeLegacyUpgrade(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_PASSWORD_BYTES) {
            return passwordEncoder.encode(password);
        }
        return BCRYPT_SHA256_PREFIX + passwordEncoder.encode(CryptoUtil.sha256(password));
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

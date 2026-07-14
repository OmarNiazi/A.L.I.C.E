package com.alice.api.service;

import com.alice.api.db.AuthenticationSessionDAO;
import com.alice.api.dto.UserResponse;
import com.alice.api.security.SessionPrincipal;
import com.alice.api.util.CryptoUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
public class SessionService {

    static final Duration SESSION_TTL = Duration.ofHours(12);
    private static final int TOKEN_BYTES = 32;
    private static final int MAX_TOKEN_LENGTH = 512;

    private final AuthenticationSessionDAO sessionDAO;
    private final SecureRandom secureRandom;
    private final Clock clock;

    @Autowired
    public SessionService(AuthenticationSessionDAO sessionDAO) {
        this(sessionDAO, new SecureRandom(), Clock.systemUTC());
    }

    SessionService(AuthenticationSessionDAO sessionDAO, SecureRandom secureRandom, Clock clock) {
        this.sessionDAO = sessionDAO;
        this.secureRandom = secureRandom;
        this.clock = clock;
    }

    public IssuedSession issue(UserResponse user, String ipAddress) throws SQLException {
        byte[] randomBytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(randomBytes);
        String accessToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        String tokenHash = CryptoUtil.sha256(accessToken);
        Instant expiresAt = clock.instant().plus(SESSION_TTL);
        UUID sessionId = UUID.randomUUID();

        sessionDAO.createSession(
            sessionId,
            user.getPublicKey(),
            user.getRole(),
            tokenHash,
            expiresAt,
            normalizeIpAddress(ipAddress)
        );
        return new IssuedSession(accessToken, expiresAt.getEpochSecond());
    }

    public SessionPrincipal authenticate(String accessToken) throws SQLException {
        if (accessToken == null || accessToken.isBlank()
                || accessToken.length() > MAX_TOKEN_LENGTH) {
            return null;
        }
        return sessionDAO.findActiveByTokenHash(CryptoUtil.sha256(accessToken));
    }

    public boolean revoke(UUID sessionId) throws SQLException {
        return sessionDAO.revokeSession(sessionId);
    }

    private String normalizeIpAddress(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) return null;
        String normalized = ipAddress.strip();
        return normalized.length() <= 45 ? normalized : normalized.substring(0, 45);
    }

    public record IssuedSession(String accessToken, long expiresAt) {}
}

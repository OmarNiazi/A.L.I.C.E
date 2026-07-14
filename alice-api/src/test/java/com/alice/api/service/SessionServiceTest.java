package com.alice.api.service;

import com.alice.api.db.AuthenticationSessionDAO;
import com.alice.api.dto.UserResponse;
import com.alice.api.security.SessionPrincipal;
import com.alice.api.util.CryptoUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Tag("unit")
class SessionServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-15T00:00:00Z");

    @Test
    void springContextSelectsTheProductionConstructor() {
        AuthenticationSessionDAO dao = mock(AuthenticationSessionDAO.class);
        try (AnnotationConfigApplicationContext context =
                 new AnnotationConfigApplicationContext()) {
            context.registerBean(AuthenticationSessionDAO.class, () -> dao);
            context.register(SessionService.class);
            context.refresh();

            assertNotNull(context.getBean(SessionService.class));
        }
    }

    @Test
    void issue_generatesThirtyTwoRandomBytesStoresOnlyHashAndSetsTwelveHourExpiry()
            throws Exception {
        AuthenticationSessionDAO dao = mock(AuthenticationSessionDAO.class);
        SecureRandom random = mock(SecureRandom.class);
        byte[] expectedRandom = new byte[32];
        for (int i = 0; i < expectedRandom.length; i++) expectedRandom[i] = (byte) i;
        doAnswer(invocation -> {
            byte[] destination = invocation.getArgument(0);
            System.arraycopy(expectedRandom, 0, destination, 0, expectedRandom.length);
            return null;
        }).when(random).nextBytes(any(byte[].class));
        SessionService service = new SessionService(
            dao, random, Clock.fixed(NOW, ZoneOffset.UTC));
        UserResponse user = new UserResponse(
            "public-key", "sender", "Sender", "SENDER", "ACTIVE");

        SessionService.IssuedSession issued = service.issue(user, " 10.0.0.1 ");

        assertArrayEquals(expectedRandom,
            Base64.getUrlDecoder().decode(issued.accessToken()));
        assertEquals(NOW.plus(SessionService.SESSION_TTL).getEpochSecond(), issued.expiresAt());

        ArgumentCaptor<UUID> sessionId = ArgumentCaptor.forClass(UUID.class);
        ArgumentCaptor<String> storedHash = ArgumentCaptor.forClass(String.class);
        verify(dao).createSession(
            sessionId.capture(),
            org.mockito.ArgumentMatchers.eq("public-key"),
            org.mockito.ArgumentMatchers.eq("SENDER"),
            storedHash.capture(),
            org.mockito.ArgumentMatchers.eq(NOW.plus(SessionService.SESSION_TTL)),
            org.mockito.ArgumentMatchers.eq("10.0.0.1"));
        assertNotNull(sessionId.getValue());
        assertEquals(CryptoUtil.sha256(issued.accessToken()), storedHash.getValue());
        assertNotEquals(issued.accessToken(), storedHash.getValue());
    }

    @Test
    void authenticate_hashesBearerTokenBeforeLookup() throws Exception {
        AuthenticationSessionDAO dao = mock(AuthenticationSessionDAO.class);
        SessionService service = serviceWithMocks(dao);
        SessionPrincipal expected = principal();
        when(dao.findActiveByTokenHash(CryptoUtil.sha256("opaque-token")))
            .thenReturn(expected);

        SessionPrincipal actual = service.authenticate("opaque-token");

        assertSame(expected, actual);
        verify(dao).findActiveByTokenHash(CryptoUtil.sha256("opaque-token"));
        verify(dao, never()).findActiveByTokenHash("opaque-token");
    }

    @Test
    void authenticate_rejectsBlankAndOversizedTokensWithoutDatabaseLookup() throws Exception {
        AuthenticationSessionDAO dao = mock(AuthenticationSessionDAO.class);
        SessionService service = serviceWithMocks(dao);

        assertNull(service.authenticate("   "));
        assertNull(service.authenticate("x".repeat(513)));

        verifyNoInteractions(dao);
    }

    @Test
    void revoke_targetsOnlyAuthenticatedSessionId() throws Exception {
        AuthenticationSessionDAO dao = mock(AuthenticationSessionDAO.class);
        SessionService service = serviceWithMocks(dao);
        UUID sessionId = UUID.randomUUID();
        when(dao.revokeSession(sessionId)).thenReturn(true);

        boolean revoked = service.revoke(sessionId);

        assertEquals(true, revoked);
        verify(dao).revokeSession(sessionId);
    }

    @Test
    void issue_truncatesOversizedForwardedAddressToDatabaseWidth() throws Exception {
        AuthenticationSessionDAO dao = mock(AuthenticationSessionDAO.class);
        SessionService service = serviceWithMocks(dao);

        service.issue(
            new UserResponse("pk", "user", "User", "RECEIVER"),
            "x".repeat(60));

        verify(dao).createSession(
            any(UUID.class), anyString(), anyString(), anyString(), any(Instant.class),
            org.mockito.ArgumentMatchers.eq("x".repeat(45)));
    }

    private SessionService serviceWithMocks(AuthenticationSessionDAO dao) {
        return new SessionService(
            dao, mock(SecureRandom.class), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private SessionPrincipal principal() {
        return new SessionPrincipal(
            UUID.randomUUID(), "pk", "user", "User", "SENDER",
            NOW.plus(SessionService.SESSION_TTL).getEpochSecond());
    }
}

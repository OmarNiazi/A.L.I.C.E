package com.alice.api.controller;

import com.alice.api.dto.LoginRequest;
import com.alice.api.dto.LoginResponse;
import com.alice.api.dto.RegisterRequest;
import com.alice.api.dto.RegisterResponse;
import com.alice.api.dto.UserResponse;
import com.alice.api.security.SessionPrincipal;
import com.alice.api.service.AuthService;
import com.alice.api.service.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;

import static com.alice.api.controller.TestSessionPrincipals.principal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Tag("unit")
class AuthControllerTest {

    private AuthService authService;
    private SessionService sessionService;
    private HttpServletRequest httpRequest;
    private AuthController controller;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        sessionService = mock(SessionService.class);
        httpRequest = mock(HttpServletRequest.class);
        when(httpRequest.getRemoteAddr()).thenReturn("203.0.113.10");
        controller = new AuthController(authService, sessionService);
    }

    @Test
    void login_successReturnsNestedUserOpaqueTokenAndEpochExpiry() throws Exception {
        LoginRequest request = loginRequest();
        UserResponse user = user();
        when(authService.login("sender", "secret1")).thenReturn(user);
        when(sessionService.issue(user, "203.0.113.10"))
            .thenReturn(new SessionService.IssuedSession("opaque-token", 1_800_000_000L));

        ResponseEntity<?> response = controller.login(request, httpRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        LoginResponse body = (LoginResponse) response.getBody();
        assertSame(user, body.user());
        assertEquals("opaque-token", body.accessToken());
        assertEquals(1_800_000_000L, body.expiresAt());
    }

    @Test
    void login_invalidCredentialsDoesNotIssueSession() throws Exception {
        LoginRequest request = loginRequest();
        when(authService.login("sender", "secret1")).thenReturn(null);

        ResponseEntity<?> response = controller.login(request, httpRequest);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verify(sessionService, never()).issue(
            org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void register_successAddsSessionWithoutRemovingPrivateKey() throws Exception {
        RegisterRequest request = registerRequest();
        RegisterResponse registration = new RegisterResponse(user(), "private-key");
        registration.setAccessToken("opaque-token");
        registration.setExpiresAt(1_800_000_000L);
        when(authService.registerAndIssueSession(
                "sender", "secret1", "Sender", "SENDER", "203.0.113.10"))
            .thenReturn(registration);

        ResponseEntity<?> response = controller.register(request, httpRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        RegisterResponse body = (RegisterResponse) response.getBody();
        assertEquals("private-key", body.getPrivateKey());
        assertEquals("opaque-token", body.getAccessToken());
        assertEquals(1_800_000_000L, body.getExpiresAt());
    }

    @Test
    void logout_revokesOnlyAuthenticatedSession() throws Exception {
        SessionPrincipal authenticated = principal("sender-pk");

        ResponseEntity<?> response = controller.logout(authenticated);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(sessionService).revoke(authenticated.sessionId());
    }

    @Test
    void logout_databaseFailurePreservesDetail() throws Exception {
        SessionPrincipal authenticated = principal("sender-pk");
        when(sessionService.revoke(authenticated.sessionId()))
            .thenThrow(new SQLException("database offline"));

        ResponseEntity<?> response = controller.logout(authenticated);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertTrue(response.getBody().toString().contains("database offline"));
    }

    private LoginRequest loginRequest() {
        LoginRequest request = new LoginRequest();
        request.setUsername("sender");
        request.setPassword("secret1");
        return request;
    }

    private RegisterRequest registerRequest() {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("sender");
        request.setPassword("secret1");
        request.setFriendlyName("Sender");
        request.setRole("SENDER");
        return request;
    }

    private UserResponse user() {
        return new UserResponse(
            "sender-pk", "sender", "Sender", "SENDER", "ACTIVE");
    }
}

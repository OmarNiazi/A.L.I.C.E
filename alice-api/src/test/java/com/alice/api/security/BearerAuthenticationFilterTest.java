package com.alice.api.security;

import com.alice.api.service.SessionService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Tag("unit")
class BearerAuthenticationFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void missingAuthorizationHeader_defersToSecurityChain() throws Exception {
        SessionService sessions = mock(SessionService.class);
        BearerAuthenticationFilter filter = new BearerAuthenticationFilter(sessions);
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();

        filter.doFilter(request, response, markingChain(invoked));

        assertTrue(invoked.get());
        verify(sessions, never()).authenticate(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void malformedAuthorizationHeader_isRejectedBeforeLookup() throws Exception {
        SessionService sessions = mock(SessionService.class);
        BearerAuthenticationFilter filter = new BearerAuthenticationFilter(sessions);
        MockHttpServletRequest request = request();
        request.addHeader("Authorization", "Basic abc123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();

        filter.doFilter(request, response, markingChain(invoked));

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("Bearer token required"));
        assertFalse(invoked.get());
        verify(sessions, never()).authenticate(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void bearerTokenContainingWhitespace_isRejected() throws Exception {
        SessionService sessions = mock(SessionService.class);
        BearerAuthenticationFilter filter = new BearerAuthenticationFilter(sessions);
        MockHttpServletRequest request = request();
        request.addHeader("Authorization", "Bearer two tokens");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, markingChain(new AtomicBoolean()));

        assertEquals(401, response.getStatus());
        verify(sessions, never()).authenticate(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void invalidExpiredOrRevokedSession_isRejected() throws Exception {
        SessionService sessions = mock(SessionService.class);
        when(sessions.authenticate("expired-token")).thenReturn(null);
        BearerAuthenticationFilter filter = new BearerAuthenticationFilter(sessions);
        MockHttpServletRequest request = request();
        request.addHeader("Authorization", "Bearer expired-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();

        filter.doFilter(request, response, markingChain(invoked));

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("expired, revoked, or inactive"));
        assertFalse(invoked.get());
    }

    @Test
    void validSession_populatesPrincipalAndRoleOnlyForDownstreamRequest() throws Exception {
        SessionService sessions = mock(SessionService.class);
        SessionPrincipal principal = principal();
        when(sessions.authenticate("valid-token")).thenReturn(principal);
        BearerAuthenticationFilter filter = new BearerAuthenticationFilter(sessions);
        MockHttpServletRequest request = request();
        request.addHeader("Authorization", "bearer valid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<Authentication> downstream = new AtomicReference<>();
        FilterChain chain = (req, res) -> downstream.set(
            SecurityContextHolder.getContext().getAuthentication());

        filter.doFilter(request, response, chain);

        assertSame(principal, downstream.get().getPrincipal());
        assertEquals("ROLE_COURIER",
            downstream.get().getAuthorities().iterator().next().getAuthority());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void databaseFailure_preservesDiagnosticDetailAndDoesNotInvokeController()
            throws Exception {
        SessionService sessions = mock(SessionService.class);
        when(sessions.authenticate("token"))
            .thenThrow(new SQLException("database offline"));
        BearerAuthenticationFilter filter = new BearerAuthenticationFilter(sessions);
        MockHttpServletRequest request = request();
        request.addHeader("Authorization", "Bearer token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean();

        filter.doFilter(request, response, markingChain(invoked));

        assertEquals(500, response.getStatus());
        assertTrue(response.getContentAsString().contains("database offline"));
        assertFalse(invoked.get());
    }

    private MockHttpServletRequest request() {
        return new MockHttpServletRequest("GET", "/api/admin/dashboard");
    }

    private FilterChain markingChain(AtomicBoolean invoked) {
        return (request, response) -> invoked.set(true);
    }

    private SessionPrincipal principal() {
        return new SessionPrincipal(
            UUID.randomUUID(), "courier-pk", "courier", "Courier",
            "COURIER", 2_000_000_000L);
    }
}

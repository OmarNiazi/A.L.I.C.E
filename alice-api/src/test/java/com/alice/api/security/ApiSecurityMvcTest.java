package com.alice.api.security;

import com.alice.api.controller.AdminDashboardController;
import com.alice.api.controller.AuthController;
import com.alice.api.db.AdminDashboardDAO;
import com.alice.api.dto.UserResponse;
import com.alice.api.service.AuthService;
import com.alice.api.service.SessionService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("unit")
@WebMvcTest(controllers = {AdminDashboardController.class, AuthController.class})
@Import({SecurityConfig.class, BearerAuthenticationFilter.class})
class ApiSecurityMvcTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private AdminDashboardDAO dashboardDAO;

    @MockBean
    private SessionService sessionService;

    @MockBean
    private AuthService authService;

    @Test
    void publicLogin_acceptsCredentialsWithoutPreexistingBearerToken() throws Exception {
        UserResponse user = user();
        when(authService.login("sender", "secret1")).thenReturn(user);
        when(sessionService.issue(eq(user), any()))
            .thenReturn(new SessionService.IssuedSession("new-token", 1_800_000_000L));

        mvc.perform(post("/api/auth/login")
                .header("Authorization", "Bearer expired-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"username":"sender","password":"secret1"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.user.publicKey").value("real-pk"))
            .andExpect(jsonPath("$.accessToken").value("new-token"))
            .andExpect(jsonPath("$.expiresAt").value(1_800_000_000L));
        verify(sessionService, never()).authenticate("expired-token");
    }

    @Test
    void protectedRoute_rejectsCallerPkSpoofWithoutBearerToken() throws Exception {
        mvc.perform(get("/api/admin/dashboard")
                .queryParam("callerPK", "spoofed-admin-pk"))
            .andExpect(status().isUnauthorized())
            .andExpect(content().string(
                org.hamcrest.Matchers.containsString("Authentication required")));

        verify(dashboardDAO, never()).getDashboard(any());
    }

    @Test
    void protectedRoute_rejectsInvalidBearerTokenBeforeController() throws Exception {
        when(sessionService.authenticate("invalid-token")).thenReturn(null);

        mvc.perform(get("/api/admin/dashboard")
                .header("Authorization", "Bearer invalid-token"))
            .andExpect(status().isUnauthorized())
            .andExpect(content().string(
                org.hamcrest.Matchers.containsString("expired, revoked, or inactive")));

        verify(dashboardDAO, never()).getDashboard(any());
    }

    @Test
    void protectedRoute_usesAuthenticatedPublicKeyAndIgnoresCallerPkQuery() throws Exception {
        when(sessionService.authenticate("valid-token")).thenReturn(principal());

        mvc.perform(get("/api/admin/dashboard")
                .queryParam("callerPK", "spoofed-admin-pk")
                .header("Authorization", "Bearer valid-token"))
            .andExpect(status().isOk());

        verify(dashboardDAO).getDashboard("real-pk");
        verify(dashboardDAO, never()).getDashboard("spoofed-admin-pk");
    }

    @Test
    void logout_isProtected() throws Exception {
        mvc.perform(post("/api/auth/logout"))
            .andExpect(status().isUnauthorized());
    }

    private SessionPrincipal principal() {
        return new SessionPrincipal(
            UUID.randomUUID(), "real-pk", "sender", "Sender", "SENDER",
            1_800_000_000L);
    }

    private UserResponse user() {
        return new UserResponse(
            "real-pk", "sender", "Sender", "SENDER", "ACTIVE");
    }
}
